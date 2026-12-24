package com.examhelper.api.question_generation.port.inbound

import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.question_generation.port.inbound.result.QuestionGenerationView

interface GetQuestionGenerationUseCase {
    fun execute(generationId: QuestionGenerationId, memberId: MemberId): QuestionGenerationView
}
