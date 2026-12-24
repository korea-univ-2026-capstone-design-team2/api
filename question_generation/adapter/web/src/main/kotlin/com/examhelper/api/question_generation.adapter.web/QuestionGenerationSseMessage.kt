package com.examhelper.api.question_generation.adapter.web

import com.examhelper.api.question_generation.adapter.web.response.QuestionGeneratedSseResponse

// 실시간 알림과 구독 시 재전송이 같은 형태를 쓴다
data class QuestionGenerationSseMessage(
    val name: String,
    val data: Any,
    val terminal: Boolean = false,
) {
    companion object {
        fun connected() = QuestionGenerationSseMessage(name = "connected", data = "connected")

        fun questionGenerated(generationId: Long, questionId: Long) = QuestionGenerationSseMessage(
            name = "question-generated",
            data = QuestionGeneratedSseResponse(
                generationId = generationId.toString(),
                questionId = questionId.toString(),
            ),
        )

        fun completed(generationId: Long, successCount: Int, failureCount: Int) = QuestionGenerationSseMessage(
            name = "generation-completed",
            data = mapOf(
                "generationId" to generationId.toString(),
                "successCount" to successCount,
                "failureCount" to failureCount,
            ),
            terminal = true,
        )

        fun failed(generationId: Long, reason: String) = QuestionGenerationSseMessage(
            name = "generation-failed",
            data = mapOf(
                "generationId" to generationId.toString(),
                "reason" to reason,
            ),
            terminal = true,
        )
    }
}
