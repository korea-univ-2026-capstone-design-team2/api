package com.examhelper.api.exam.adapter.messaging.message

data class QuestionGenerationFailedMessage(
    val generationId: Long,
    val reason: String
)
