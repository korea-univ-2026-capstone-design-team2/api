package com.examhelper.api.exam.application

import com.examhelper.api.exam.domain.exception.ExamException
import com.examhelper.api.exam.port.inbound.FailExamGenerationUseCase
import com.examhelper.api.exam.port.inbound.command.FailExamGenerationCommand
import com.examhelper.api.exam.port.outbound.ExamStore
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class FailExamGenerationService(
    private val examStore: ExamStore
) : FailExamGenerationUseCase {
    @Transactional
    override fun execute(command: FailExamGenerationCommand) {
        val exam = examStore.loadByGenerationIdForUpdate(command.generationId)
            ?: throw ExamException.NotFoundByGenerationId(command.generationId.value)

        exam.failGeneration(command.reason)

        examStore.save(exam)
    }
}
