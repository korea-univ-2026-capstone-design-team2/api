package com.examhelper.api.question_generation.adapter.web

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
            message = QuestionGenerationSseMessage.questionGenerated(event.generationId, event.questionId),
        )
    }

    @TransactionalEventListener(fallbackExecution = true)
    fun handle(event: GenerationCompletedEvent) {
        registry.send(
            generationId = event.generationId,
            message = QuestionGenerationSseMessage.completed(
                generationId = event.generationId,
                successCount = event.successCount,
                failureCount = event.failureCount,
            ),
        )
    }

    @TransactionalEventListener(fallbackExecution = true)
    fun handle(event: GenerationFailedEvent) {
        registry.send(
            generationId = event.generationId,
            message = QuestionGenerationSseMessage.failed(event.generationId, event.reason),
        )
    }
}
