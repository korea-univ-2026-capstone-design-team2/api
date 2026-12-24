package com.examhelper.api.question_generation.port.outbound

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId

interface GeneratedQuestionQueryPort {
    fun findQuestionIds(generationId: QuestionGenerationId): List<QuestionId>
}
