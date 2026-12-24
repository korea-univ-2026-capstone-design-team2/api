package com.examhelper.api.question_generation.application

import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.question_generation.domain.exception.GenerationException
import com.examhelper.api.question_generation.port.inbound.GetQuestionGenerationUseCase
import com.examhelper.api.question_generation.port.inbound.result.QuestionGenerationView
import com.examhelper.api.question_generation.port.outbound.GeneratedQuestionQueryPort
import com.examhelper.api.question_generation.port.outbound.QuestionGenerationStore
import org.springframework.stereotype.Service

// SSE 구독 중에 호출되므로 트랜잭션을 열지 않는다
@Service
class GetQuestionGenerationService(
    private val questionGenerationStore: QuestionGenerationStore,
    private val generatedQuestionQueryPort: GeneratedQuestionQueryPort,
) : GetQuestionGenerationUseCase {
    override fun execute(generationId: QuestionGenerationId, memberId: MemberId): QuestionGenerationView {
        // 남의 요청은 존재 여부를 드러내지 않도록 없는 것과 똑같이 응답한다
        val state = questionGenerationStore.findState(generationId)
            ?.takeIf { it.ownerId == memberId }
            ?: throw GenerationException.NotFound(generationId.value)

        // 상태를 먼저 읽는다. 종료 상태였다면 그 뒤에 읽는 문항 목록은 빠짐이 없다
        return QuestionGenerationView(
            generationId = generationId,
            status = state.status,
            quantity = state.quantity,
            questionIds = generatedQuestionQueryPort.findQuestionIds(generationId),
            failureReason = state.failureReason,
        )
    }
}
