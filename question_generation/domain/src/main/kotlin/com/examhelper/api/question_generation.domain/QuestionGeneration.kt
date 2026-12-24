package com.examhelper.api.question_generation.domain

import com.examhelper.api.kernel.core.AggregateRoot
import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId
import com.examhelper.api.kernel.event.GenerationCompletedEvent
import com.examhelper.api.question_generation.domain.event.GenerationFailedEvent
import com.examhelper.api.question_generation.domain.event.GenerationRequestedEvent
import com.examhelper.api.kernel.event.QuestionGeneratedEvent
import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.question_generation.domain.exception.GenerationAssertionException
import com.examhelper.api.question_generation.domain.type.QuestionGenerationStatus
import com.examhelper.api.question_generation.domain.vo.QuestionGenerationRequest
import java.time.Instant

class QuestionGeneration private constructor(
    id: QuestionGenerationId,
    val memberId: MemberId,
    val request: QuestionGenerationRequest,
    status: QuestionGenerationStatus,
    failureReason: String?,
    val createdAt: Instant,
    updatedAt: Instant,
) : AggregateRoot<QuestionGenerationId>(id) {
    var status: QuestionGenerationStatus = status
        private set

    var failureReason: String? = failureReason
        private set

    var updatedAt: Instant = updatedAt
        private set

    // ── 상태 전이 ─────────────────────────────────────────────
    fun markQuestionGenerated(
        questionId: QuestionId,
        ordering: Int,
    ) {
        addDomainEvent(
            QuestionGeneratedEvent(
                generationId = id.value,
                questionId = questionId.value,
                ordering = ordering,
                occurredAt = Instant.now(),
            )
        )
    }

    fun complete(successCount: Int, failureCount: Int): QuestionGeneration {
        checkPending()
        status = QuestionGenerationStatus.COMPLETED
        updatedAt = Instant.now()
        addDomainEvent(
            GenerationCompletedEvent(
                generationId = id.value,
                occurredAt = updatedAt,
                successCount = successCount,
                failureCount = failureCount
            )
        )
        return this
    }

    fun fail(reason: String): QuestionGeneration {
        checkPending()
        status = QuestionGenerationStatus.FAILED
        val truncatedReason = truncateReason(reason)
        failureReason = truncatedReason
        updatedAt = Instant.now()
        addDomainEvent(
            GenerationFailedEvent(
                generationId = id.value,
                reason = truncatedReason,
                occurredAt = updatedAt,
            )
        )
        return this
    }

    // 저장 컬럼 길이를 넘으면 실패 상태 저장 자체가 실패한다. 서로게이트 쌍이 잘리지 않게 한다
    private fun truncateReason(reason: String): String {
        if (reason.length <= MAX_FAILURE_REASON_LENGTH) return reason

        val truncated = reason.take(MAX_FAILURE_REASON_LENGTH)
        return if (truncated.last().isHighSurrogate()) truncated.dropLast(1) else truncated
    }

    // ── 내부 가드 ─────────────────────────────────────────────

    private fun checkPending() {
        check(status == QuestionGenerationStatus.PENDING) {
            throw GenerationAssertionException.AlreadyTerminated(id.value, status.name)
        }
    }

    // ── 팩토리 ───────────────────────────────────────────────

    companion object {
        const val MAX_FAILURE_REASON_LENGTH = 500

        fun create(
            id: QuestionGenerationId,
            memberId: MemberId,
            request: QuestionGenerationRequest,
        ): QuestionGeneration {
            val now = Instant.now()
            return QuestionGeneration(
                id = id,
                memberId = memberId,
                request = request,
                status = QuestionGenerationStatus.PENDING,
                failureReason = null,
                createdAt = now,
                updatedAt = now,
            ).also {
                it.addDomainEvent(
                    GenerationRequestedEvent(
                        generationId = id.value,
                        subject = request.subject.name,
                        questionType = request.questionType.name,
                        quantity = request.quantity,
                        occurredAt = now
                    )
                )
            }
        }

        fun of(
            id: QuestionGenerationId,
            memberId: MemberId,
            request: QuestionGenerationRequest,
            status: QuestionGenerationStatus,
            failureReason: String?,
            createdAt: Instant,
            updatedAt: Instant,
        ): QuestionGeneration = QuestionGeneration(
            id = id,
            memberId = memberId,
            request = request,
            status = status,
            failureReason = failureReason,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}
