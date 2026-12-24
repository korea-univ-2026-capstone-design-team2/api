package com.examhelper.api.question_generation.application

import com.examhelper.api.kernel.core.DomainEventPublisher
import com.examhelper.api.kernel.identifier.QuestionId
import com.examhelper.api.question_generation.domain.QuestionGeneration
import com.examhelper.api.question_generation.port.outbound.QuestionCreationPort
import com.examhelper.api.question_generation.port.outbound.QuestionGenerationStore
import com.examhelper.api.question_generation.port.outbound.command.QuestionCreationCommand
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * 생성 파이프라인에서 함께 커밋되어야 하는 변경(상태·문제·Outbox)을 짧은 트랜잭션으로 묶는다.
 * 파이프라인 전체를 묶으면 LLM 호출 동안 DB 커넥션을 점유하므로 저장 구간만 분리했다.
 */
@Component
class QuestionGenerationWriter(
    private val questionGenerationStore: QuestionGenerationStore,
    private val questionCreationPort: QuestionCreationPort,
    private val domainEventPublisher: DomainEventPublisher,
) {
    @Transactional
    fun saveAndPublish(generation: QuestionGeneration) {
        questionGenerationStore.save(generation)
        domainEventPublisher.publishFrom(generation)
    }

    @Transactional
    fun createQuestion(
        generation: QuestionGeneration,
        command: QuestionCreationCommand,
        ordering: Int,
    ): QuestionId {
        val questionId = questionCreationPort.create(command).questionId

        // 문제들이 병렬로 생성되므로 이벤트 등록과 회수를 한 번에 처리한다
        val events = synchronized(generation) {
            generation.markQuestionGenerated(questionId = questionId, ordering = ordering)
            generation.clearDomainEvents()
        }
        domainEventPublisher.publishAll(events)

        return questionId
    }
}
