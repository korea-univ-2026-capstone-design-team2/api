package com.examhelper.api.question_generation.port.inbound.result

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId
import com.examhelper.api.question_generation.domain.type.QuestionGenerationStatus

data class QuestionGenerationView(
    val generationId: QuestionGenerationId,
    val status: QuestionGenerationStatus,
    val quantity: Int,
    val questionIds: List<QuestionId>,
    val failureReason: String?,
) {
    val successCount: Int get() = questionIds.size

    val failureCount: Int
        get() = if (status == QuestionGenerationStatus.PENDING) 0 else (quantity - successCount).coerceAtLeast(0)
}
