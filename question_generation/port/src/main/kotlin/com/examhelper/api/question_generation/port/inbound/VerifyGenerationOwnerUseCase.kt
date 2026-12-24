package com.examhelper.api.question_generation.port.inbound

import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.kernel.identifier.QuestionGenerationId

interface VerifyGenerationOwnerUseCase {
    fun execute(generationId: QuestionGenerationId, memberId: MemberId)
}
