package com.examhelper.api.question_generation.adapter.domain_connector

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId
import com.examhelper.api.question.port.inbound.GetGeneratedQuestionIdsUseCase
import com.examhelper.api.question_generation.port.outbound.GeneratedQuestionQueryPort
import org.springframework.stereotype.Component

@Component
class GeneratedQuestionQueryAdapter(
    private val getGeneratedQuestionIdsUseCase: GetGeneratedQuestionIdsUseCase,
) : GeneratedQuestionQueryPort {
    override fun findQuestionIds(generationId: QuestionGenerationId): List<QuestionId> =
        getGeneratedQuestionIdsUseCase.execute(generationId)
}
