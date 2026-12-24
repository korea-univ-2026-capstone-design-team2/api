package com.examhelper.api.question_generation.adapter.web

import com.examhelper.api.question_generation.adapter.web.response.QuestionGeneratedSseResponse
import com.examhelper.api.kernel.event.GenerationCompletedEvent
import com.examhelper.api.question_generation.domain.event.GenerationFailedEvent
import com.examhelper.api.kernel.event.QuestionGeneratedEvent
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener

// 커밋되기 전이나 롤백된 결과가 클라이언트에 전달되지 않도록 커밋 후에 전송한다
@Component
class QuestionGenerationSseEventListener(
    private val registry: QuestionGenerationEmitterRegistry
) {
    @TransactionalEventListener(fallbackExecution = true)
    fun handle(event: QuestionGeneratedEvent) {
        registry.send(
            generationId = event.generationId,
            eventName = "question-generated",
            data = QuestionGeneratedSseResponse(
                generationId = event.generationId.toString(),
                questionId = event.questionId.toString()
            )
        )
    }

    @TransactionalEventListener(fallbackExecution = true)
    fun handle(event: GenerationCompletedEvent) {
        registry.send(
            generationId = event.generationId,
            eventName = "generation-completed",
            data = mapOf(
                "generationId" to event.generationId.toString(),
                "successCount" to event.successCount,
                "failureCount" to event.failureCount,
            )
        )
    }

    @TransactionalEventListener(fallbackExecution = true)
    fun handle(event: GenerationFailedEvent) {
        registry.send(
            generationId = event.generationId,
            eventName = "generation-failed",
            data = mapOf(
                "generationId" to event.generationId.toString(),
                "reason" to event.reason,
            )
        )
    }
}
