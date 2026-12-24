package com.examhelper.api.question_generation.application

import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.question_generation.domain.exception.GenerationException
import com.examhelper.api.question_generation.port.inbound.VerifyGenerationOwnerUseCase
import com.examhelper.api.question_generation.port.outbound.QuestionGenerationStore
import org.springframework.stereotype.Service

@Service
class VerifyGenerationOwnerService(
    private val questionGenerationStore: QuestionGenerationStore,
) : VerifyGenerationOwnerUseCase {
    override fun execute(generationId: QuestionGenerationId, memberId: MemberId) {
        // 남의 요청은 존재 여부를 드러내지 않도록 없는 것과 똑같이 응답한다
        if (questionGenerationStore.findOwnerId(generationId) != memberId) {
            throw GenerationException.NotFound(generationId.value)
        }
    }
}
