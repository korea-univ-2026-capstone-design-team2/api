package com.examhelper.api.question_generation.port.outbound.result

import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.question_generation.domain.type.QuestionGenerationStatus

data class QuestionGenerationState(
    val ownerId: MemberId,
    val status: QuestionGenerationStatus,
    val quantity: Int,
    val failureReason: String?,
)
