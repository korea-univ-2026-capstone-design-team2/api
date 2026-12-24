package com.examhelper.api.exam.port.inbound.command

import com.examhelper.api.kernel.identifier.QuestionGenerationId

data class FailExamGenerationCommand(
    val generationId: QuestionGenerationId,
    val reason: String
)
