package com.examhelper.api.question_generation.port.outbound

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.question_generation.domain.QuestionGeneration
import com.examhelper.api.question_generation.port.outbound.result.QuestionGenerationState
import java.time.Instant

interface QuestionGenerationStore {
    fun save(questionGeneration: QuestionGeneration)
    fun findState(generationId: QuestionGenerationId): QuestionGenerationState?
    fun findPendingCreatedBefore(createdBefore: Instant): List<QuestionGeneration>
}
