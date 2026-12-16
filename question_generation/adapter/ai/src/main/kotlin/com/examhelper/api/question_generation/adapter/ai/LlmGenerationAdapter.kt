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
    private val retryExecutor: RetryExecutor,
    private val retryProperties: LlmRetryProperties,
) : LlmGenerationPort {

    private val logger = KotlinLogging.logger {}

    private val systemPrompt: String = resourceLoader
        .getResource("classpath:prompts/question-generation.system.prompt")
        .getContentAsString(Charsets.UTF_8)

    init {
        val options = chatModel.options as? OpenAiChatOptions
            ?: error("OpenAiChatOptions가 필요합니다.")

        check(options.streamOptions?.includeUsage() == true) {
            "LLM Streaming의 토큰 사용량 수집이 활성화되어야 합니다."
        }
    }

    // ── 문제 생성 ─────────────────────────────

    override suspend fun generate(command: LlmGenerationCommand): LlmGenerationResult {
        val measurement = metrics.startGeneration()

        try {
            val prompt = Prompt(
                SystemMessage(systemPrompt),
                UserMessage(promptAssembler.assembleUserPrompt(command)),
            )

            val result = retryExecutor.execute(retryProperties.llm) {
                val callResult = callLlm(prompt)

                ParsedLlmResponse(
                    callResult = callResult,
                    response = parseResponse(callResult.rawJson),
                )
            }

            val usage = tokenUsageMapper.toDomain(
                result.callResult.model,
                result.callResult.usage,
            )

            return responseMapper.toDomain(
                result.response,
                usage,
            )
        } finally {
            measurement.stop()
        }
    }

    // ── Non-blocking LLM 호출 ──────────────────

    private suspend fun callLlm(prompt: Prompt): LlmCallResult {
        return toLlmCallResult(collectLlmStream(prompt))
    }

    private fun toLlmCallResult(result: LlmStreamResult): LlmCallResult {
        validateFinishReason(result.finishReason)

        if (result.content.isBlank()) throw LlmGenerationException.Retryable.EmptyResponse()

        val usage = result.usage ?: throw LlmGenerationException.NonRetryable.MissingUsage()
        val model = result.model ?: chatModel.options.model?.takeIf { it.isNotBlank() }
        ?: throw LlmGenerationException.NonRetryable.MissingModel()

        return LlmCallResult(
            rawJson = result.content,
            usage = usage,
            model = model,
        )
    }

    private suspend fun collectLlmStream(prompt: Prompt): LlmStreamResult {
        val content = StringBuilder()

        var usage: Usage? = null
        var model: String? = null
        var finishReason: String? = null
        var streamCompleted = false

        try {
            chatModel.stream(prompt)
                .asFlow()
                .collect { response ->
                    val metadata = response.metadata

                    response.result?.let { generation ->
                        generation.output.text?.let(content::append)
                        generation.metadata.finishReason
                            ?.let(::normalizeFinishReason)
                            ?.let { finishReason = it }
                    }

                    if (metadata.usage.totalTokens > 0) usage = metadata.usage

                    metadata.model.takeIf { it.isNotBlank() }?.let { model = it }
                }

            streamCompleted = true

        } catch (ex: Exception) {
            val classified = classifyApiException(ex)

            logger.warn(ex) {
                "LLM API 호출 실패: " +
                        "type=${classified.javaClass.simpleName}, " +
                        "retryable=${classified is LlmGenerationException.Retryable}"
            }

            throw classified

        } finally {
            metrics.recordAttemptUsage(
                totalTokens = usage?.totalTokens,
                streamCompleted = streamCompleted,
            )
        }

        return LlmStreamResult(
            content = content.toString(),
            usage = usage,
            model = model,
            finishReason = finishReason,
        )
    }

    // ── 응답 종료 상태 검증 ────────────────────

    private fun validateFinishReason(finishReason: String?): Unit =
        when (finishReason) {
            "stop" -> Unit
            "length" -> throw LlmGenerationException.NonRetryable.OutputTokenLimitExceeded()
            "content_filter" ->
                throw LlmGenerationException.NonRetryable.ContentPolicyViolation(
                    "LLM 콘텐츠 필터에 의해 생성이 중단되었습니다.",
                )
            "tool_calls", "function_call" -> throw LlmGenerationException.NonRetryable.UnexpectedToolCall()
            null, "", "_unknown" -> throw LlmGenerationException.Retryable.IncompleteResponse()
            else -> throw LlmGenerationException.NonRetryable.UnsupportedFinishReason(finishReason)
        }

    private fun normalizeFinishReason(finishReason: String?): String? =
        finishReason?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "_unknown" }

    // ── API 예외 분류 ──────────────────────────

    private fun classifyApiException(
        exception: Exception,
    ): LlmGenerationException {
        val causes = getCauseChain(exception)

        var generationException: LlmGenerationException? = null
        var serviceException: OpenAIServiceException? = null
        var networkException: Throwable? = null
        var hasPermanentSslError = false

        for (cause in causes) {
            when (cause) {
                is CancellationException -> throw cause
                is LlmGenerationException -> if (generationException == null) generationException = cause
                is OpenAIServiceException -> if (serviceException == null) serviceException = cause
            }

            if (networkException == null && isNetworkException(cause)) networkException = cause

            if (cause is SSLHandshakeException || cause is SSLPeerUnverifiedException) {
                hasPermanentSslError = true
            }
        }

        generationException?.let { return it }
        serviceException?.let { return classifyServiceException(it) }
        networkException?.let { return classifyNetworkException(it, hasPermanentSslError) }

        return LlmGenerationException.NonRetryable.ApiCallFailed(exception)
    }

    private fun classifyServiceException(exception: OpenAIServiceException): LlmGenerationException =
        when (exception.statusCode()) {
            429 -> classifyRateLimitException(exception)
            408, 409, in 500..599 -> LlmGenerationException.Retryable.ApiCallFailed(exception)
            else -> LlmGenerationException.NonRetryable.ApiCallFailed(exception)
        }

    private fun classifyRateLimitException(exception: OpenAIServiceException): LlmGenerationException =
        if (isQuotaExceeded(exception)) LlmGenerationException.NonRetryable.QuotaExceeded(exception)
        else {
            LlmGenerationException.Retryable.RateLimited(
                retryAfterMillis = resolveRetryAfterMillis(exception),
                cause = exception,
            )
        }

    private fun classifyNetworkException(
        exception: Throwable,
        hasPermanentSslError: Boolean
    ): LlmGenerationException =
        if (hasPermanentSslError) LlmGenerationException.NonRetryable.ApiCallFailed(exception)
        else LlmGenerationException.Retryable.ApiCallFailed(exception)

    private fun isNetworkException(
        exception: Throwable,
    ): Boolean = exception is OpenAIIoException || exception is IOException || exception is TimeoutException

    private fun hasPermanentSslError(causes: List<Throwable>): Boolean =
        causes.any { it is SSLHandshakeException || it is SSLPeerUnverifiedException }

    private fun isQuotaExceeded(exception: OpenAIServiceException): Boolean =
        exception.code().orElse("") == "insufficient_quota" ||
                exception.type().orElse("") == "insufficient_quota"

    private fun getCauseChain(exception: Throwable): List<Throwable> {
        val causes = mutableListOf<Throwable>()
        var current: Throwable? = exception

        while (current != null) {
            val cause = current

            if (causes.any { it === cause }) break

            causes.add(cause)
            current = cause.cause
        }

        return causes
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
                    IllegalArgumentException("LLM JSON 응답이 null입니다."),
                )

        } catch (ex: JacksonException) {
            throw LlmGenerationException.Retryable.ResponseParseFailed(ex)
        }
    }

    private data class ParsedLlmResponse(
        val callResult: LlmCallResult,
        val response: LlmGenerationResponse,
    )

    private data class LlmStreamResult(
        val content: String,
        val usage: Usage?,
        val model: String?,
        val finishReason: String?,
    )

    private data class LlmCallResult(
        val rawJson: String,
        val usage: Usage,
        val model: String,
    )
}
