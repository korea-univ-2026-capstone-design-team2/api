package com.examhelper.api.question.port.inbound

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId

interface GetGeneratedQuestionIdsUseCase {
    fun execute(generationId: QuestionGenerationId): List<QuestionId>
}
