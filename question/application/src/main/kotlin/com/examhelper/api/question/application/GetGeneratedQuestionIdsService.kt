package com.examhelper.api.question.application

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId
import com.examhelper.api.question.port.inbound.GetGeneratedQuestionIdsUseCase
import com.examhelper.api.question.port.outbound.QuestionStore
import org.springframework.stereotype.Service

// SSE 구독 중에 호출되므로 트랜잭션을 열지 않는다
@Service
class GetGeneratedQuestionIdsService(
    private val questionStore: QuestionStore,
) : GetGeneratedQuestionIdsUseCase {
    override fun execute(generationId: QuestionGenerationId): List<QuestionId> =
        questionStore.findIdsByGenerationId(generationId)
}
