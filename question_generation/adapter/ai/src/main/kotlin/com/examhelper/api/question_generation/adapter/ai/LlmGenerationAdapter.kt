package com.examhelper.api.question_generation.adapter.ai

import com.examhelper.api.infrastructure.retry.RetryExecutor
import com.examhelper.api.question_generation.adapter.ai.dto.LlmGenerationResponse
import com.examhelper.api.question_generation.adapter.ai.exception.LlmGenerationException
import com.examhelper.api.question_generation.adapter.ai.mapper.LlmGenerationResponseMapper
import com.examhelper.api.question_generation.adapter.ai.mapper.LlmTokenUsageMapper
import com.examhelper.api.question_generation.adapter.ai.metrics.LlmGenerationMetrics
import com.examhelper.api.question_generation.adapter.ai.policy.LlmRetryProperties
import com.examhelper.api.question_generation.port.outbound.LlmGenerationPort
import com.examhelper.api.question_generation.port.outbound.command.LlmGenerationCommand
import com.examhelper.api.question_generation.port.outbound.result.LlmGenerationResult
import com.openai.errors.OpenAIIoException
import com.openai.errors.OpenAIServiceException
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import mu.KotlinLogging
import org.springframework.ai.chat.messages.SystemMessage
import org.springframework.ai.chat.messages.UserMessage
import org.springframework.ai.chat.metadata.Usage
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.chat.prompt.Prompt
import org.springframework.core.io.ResourceLoader
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactive.asFlow
import org.springframework.ai.openai.OpenAiChatOptions
import tools.jackson.core.JacksonException
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

@Component
class LlmGenerationAdapter(
    private val chatModel: ChatModel,
    private val promptAssembler: PromptAssembler,
    private val responseMapper: LlmGenerationResponseMapper,
    private val tokenUsageMapper: LlmTokenUsageMapper,
    private val objectMapper: ObjectMapper,
    resourceLoader: ResourceLoader,
    private val metrics: LlmGenerationMetrics,
    private val meterRegistry: MeterRegistry,
    private val retryExecutor: RetryExecutor,
    private val retryProperties: LlmRetryProperties,
) : LlmGenerationPort {

    private val logger = KotlinLogging.logger {}

    private val systemPrompt: String = resourceLoader
        .getResource("classpath:prompts/question-generation.system.prompt")
        .getContentAsString(Charsets.UTF_8)

    private val observedTokens = meterRegistry.counter(
        "llm.generation.attempt.tokens",
    )

    private val missingUsageAttempts = meterRegistry.counter(
        "llm.generation.attempt.usage.missing",
    )

    init {
        val options = chatModel.options as? OpenAiChatOptions
            ?: error("OpenAiChatOptions가 필요합니다.")

        check(options.streamOptions?.includeUsage() == true) {
            "LLM Streaming의 토큰 사용량 수집이 활성화되어야 합니다."
        }
    }

    // ── 문제 생성 ─────────────────────────────

    override suspend fun generate(
        command: LlmGenerationCommand,
    ): LlmGenerationResult {
        val sample = Timer.start(meterRegistry)

        try {
            val prompt = Prompt(
                SystemMessage(systemPrompt),
                UserMessage(
                    promptAssembler.assembleUserPrompt(command),
                ),
            )

            val (llmCallResult, response) =
                retryExecutor.execute(retryProperties.llm) {
                    val result = callLlm(prompt)
                    result to parseResponse(result.rawJson)
                }

            val usage = tokenUsageMapper.toDomain(
                llmCallResult.model,
                llmCallResult.usage,
            )

            return responseMapper.toDomain(response, usage)

        } finally {
            sample.stop(metrics.generationTimer)
        }
    }

    // ── Non-blocking LLM 호출 ──────────────────

    private suspend fun callLlm(
        prompt: Prompt,
    ): LlmCallResult {
        val content = StringBuilder()

        var usage: Usage? = null
        var model: String? = null
        var finishReason: String? = null

        try {
            chatModel.stream(prompt)
                .asFlow()
                .collect { response ->
                    val metadata = response.metadata

                    response.result?.let { generation ->
                        generation.output.text
                            ?.let(content::append)

                        generation.metadata.finishReason
                            ?.takeIf {
                                it.isNotBlank() && it != "_UNKNOWN"
                            }
                            ?.let { finishReason = it }
                    }

                    val currentUsage = metadata.usage

                    if (currentUsage.totalTokens > 0) {
                        usage = currentUsage
                    }

                    metadata.model
                        .orEmpty()
                        .takeIf { it.isNotBlank() }
                        ?.let { model = it }
                }

        } catch (ex: CancellationException) {
            throw ex

        } catch (ex: LlmGenerationException) {
            throw ex

        } catch (ex: Exception) {
            throw classifyApiException(ex)

        } finally {
            recordAttemptUsage(usage)
        }

        validateFinishReason(finishReason)

        if (content.isBlank()) {
            throw LlmGenerationException.Retryable.EmptyResponse()
        }

        val resolvedUsage = usage
            ?: throw LlmGenerationException.NonRetryable.MissingUsage()

        val resolvedModel = model
            ?: chatModel.options.model
                ?.takeIf { it.isNotBlank() }
            ?: throw LlmGenerationException.NonRetryable.MissingModel()

        return LlmCallResult(
            rawJson = content.toString(),
            usage = resolvedUsage,
            model = resolvedModel,
        )
    }

    // ── 응답 종료 상태 검증 ────────────────────
    private fun validateFinishReason(finishReason: String?): Unit =
        when (val reason = finishReason?.trim()?.lowercase()) {
            "stop" -> Unit
            "length" -> throw LlmGenerationException.NonRetryable.OutputTokenLimitExceeded()
            "content_filter" ->
                throw LlmGenerationException.NonRetryable.ContentPolicyViolation(
                    "LLM 콘텐츠 필터에 의해 생성이 중단되었습니다.",
                )
            "tool_calls", "function_call" -> throw LlmGenerationException.NonRetryable.UnexpectedToolCall()
            null, "", "_unknown" -> throw LlmGenerationException.Retryable.IncompleteResponse()
            else -> throw LlmGenerationException.NonRetryable.UnsupportedFinishReason(reason)
        }

    // ── API 예외 분류 ──────────────────────────

    private fun classifyApiException(
        exception: Exception,
    ): LlmGenerationException =
        when (val cause = unwrapAsyncException(exception)) {
            is CancellationException -> throw cause
            is LlmGenerationException -> cause
            is OpenAIServiceException -> classifyServiceException(cause)

            is OpenAIIoException,
            is IOException,
            is TimeoutException -> classifyNetworkException(cause)

            else -> LlmGenerationException.NonRetryable.ApiCallFailed(exception)
        }

    private fun classifyServiceException(
        exception: OpenAIServiceException,
    ): LlmGenerationException =
        when (exception.statusCode()) {
            429 -> classifyRateLimitException(exception)

            408, 409, in 500..599 ->
                LlmGenerationException.Retryable.ApiCallFailed(exception)

            else ->
                LlmGenerationException.NonRetryable.ApiCallFailed(exception)
        }

    private fun classifyRateLimitException(
        exception: OpenAIServiceException,
    ): LlmGenerationException =
        if (isQuotaExceeded(exception)) {
            LlmGenerationException.NonRetryable.QuotaExceeded(exception)
        } else {
            LlmGenerationException.Retryable.RateLimited(
                retryAfterMillis = resolveRetryAfterMillis(exception),
                cause = exception,
            )
        }

    private fun classifyNetworkException(
        exception: Throwable,
    ): LlmGenerationException =
        if (hasPermanentSslError(exception)) {
            LlmGenerationException.NonRetryable.ApiCallFailed(exception)
        } else {
            LlmGenerationException.Retryable.ApiCallFailed(exception)
        }

    private fun hasPermanentSslError(
        exception: Throwable,
    ): Boolean =
        generateSequence(exception) { it.cause }
            .any {
                it is SSLHandshakeException ||
                        it is SSLPeerUnverifiedException
            }

    private fun isQuotaExceeded(
        exception: OpenAIServiceException,
    ): Boolean =
        exception.code().orElse("") == "insufficient_quota" ||
                exception.type().orElse("") == "insufficient_quota"

    private fun unwrapAsyncException(
        exception: Throwable,
    ): Throwable {
        var cause = exception

        while (cause is CompletionException ||
            cause is ExecutionException
        ) {
            cause = cause.cause ?: break
        }

        return cause
    }
    // ── Retry-After 헤더 추출 ──────────────────

    private fun resolveRetryAfterMillis(
        exception: OpenAIServiceException,
    ): Long? {
        val headers = exception.headers()

        headers.values("retry-after-ms")
            .firstOrNull()
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { it >= 0 }
            ?.let { return it }

        val retryAfter = headers.values("retry-after")
            .firstOrNull()
            ?.trim()
            ?: return null

        retryAfter.toLongOrNull()
            ?.takeIf { it in 0..Long.MAX_VALUE / 1_000 }
            ?.let { return it * 1_000 }

        return try {
            val retryAt = ZonedDateTime.parse(
                retryAfter,
                DateTimeFormatter.RFC_1123_DATE_TIME,
            ).toInstant()

            Duration.between(Instant.now(), retryAt)
                .toMillis()
                .coerceAtLeast(0)

        } catch (_: DateTimeParseException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    // ── JSON 응답 파싱 ─────────────────────────

    private fun parseResponse(
        rawJson: String,
    ): LlmGenerationResponse {
        val cleaned = rawJson
            .trim()
            .removeSurrounding("```json", "```")
            .removeSurrounding("```", "```")
            .trim()

        return try {
            val response: LlmGenerationResponse? =
                objectMapper.readValue(
                    cleaned,
                    LlmGenerationResponse::class.java,
                )

            response ?: throw LlmGenerationException.Retryable
                .ResponseParseFailed(
                    IllegalArgumentException(
                        "LLM JSON 응답이 null입니다.",
                    ),
                )

        } catch (ex: JacksonException) {
            throw LlmGenerationException.Retryable
                .ResponseParseFailed(ex)
        }
    }

    // ── 호출 시도별 Usage 관측 ──────────────────

    private fun recordAttemptUsage(
        usage: Usage?,
    ) {
        if (usage == null) {
            missingUsageAttempts.increment()

            logger.warn {
                "LLM 호출의 토큰 사용량을 확인할 수 없습니다."
            }

            return
        }

        observedTokens.increment(
            usage.totalTokens.toDouble(),
        )
    }

    private data class LlmCallResult(
        val rawJson: String,
        val usage: Usage,
        val model: String,
    )
}
