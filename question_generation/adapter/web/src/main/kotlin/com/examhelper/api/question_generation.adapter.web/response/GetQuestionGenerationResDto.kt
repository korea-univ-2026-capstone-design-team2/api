package com.examhelper.api.question_generation.adapter.web.response

import com.examhelper.api.question_generation.domain.type.QuestionGenerationStatus
import com.examhelper.api.question_generation.port.inbound.result.QuestionGenerationView

data class GetQuestionGenerationResDto(
    val generationId: String,
    val status: QuestionGenerationStatus,
    val quantity: Int,
    val successCount: Int,
    val failureCount: Int,
    val questionIds: List<String>,
    val failureReason: String?,
) {
    companion object {
        fun fromView(view: QuestionGenerationView) = GetQuestionGenerationResDto(
            generationId = view.generationId.value.toString(),
            status = view.status,
            quantity = view.quantity,
            successCount = view.successCount,
            failureCount = view.failureCount,
            questionIds = view.questionIds.map { it.value.toString() },
            failureReason = view.failureReason,
        )
    }
}
