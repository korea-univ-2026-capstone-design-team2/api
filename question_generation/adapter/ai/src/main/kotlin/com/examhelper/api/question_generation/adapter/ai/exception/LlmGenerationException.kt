package com.examhelper.api.question_generation.adapter.ai.exception

sealed class LlmGenerationException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    sealed class Retryable(
        message: String,
        cause: Throwable? = null,
    ) : LlmGenerationException(message, cause) {
        class ApiCallFailed(
            cause: Throwable,
        ) : Retryable("LLM API 호출 실패", cause)

        class RateLimited(
            val retryAfterMillis: Long?,
            cause: Throwable? = null,
        ) : Retryable("LLM API rate limit 초과", cause)

        class ResponseParseFailed(
            cause: Throwable,
        ) : Retryable("LLM 응답 파싱 실패", cause)

        class InvalidResponse(
            cause: Throwable,
        ) : Retryable("LLM 응답 검증 실패: ${cause.message}", cause)

        class EmptyResponse :
            Retryable("LLM 응답이 비어있음")

        class IncompleteResponse :
            Retryable("LLM 응답의 정상 종료를 확인할 수 없음")
    }

    sealed class NonRetryable(
        message: String,
        cause: Throwable? = null,
    ) : LlmGenerationException(message, cause) {

        class InvalidPrompt(
            message: String,
        ) : NonRetryable(message)

        class ContentPolicyViolation(
            message: String,
        ) : NonRetryable(message)

        class ApiCallFailed(
            cause: Throwable,
        ) : NonRetryable("재시도할 수 없는 LLM API 호출 실패", cause)

        class QuotaExceeded(
            cause: Throwable,
        ) : NonRetryable("LLM API 사용 한도 소진", cause)

        class MissingUsage :
            NonRetryable("LLM 토큰 사용량 정보 누락")

        class MissingModel :
            NonRetryable("LLM 모델 정보 누락")

        class OutputTokenLimitExceeded :
            NonRetryable("LLM 출력 토큰 한도 초과")

        class UnexpectedToolCall :
            NonRetryable("예상하지 않은 LLM Tool Call 응답")

        class UnsupportedFinishReason(
            finishReason: String,
        ) : NonRetryable("지원하지 않는 LLM 종료 상태: $finishReason")
    }
}