package com.examhelper.api.question_generation.application

import com.examhelper.api.question_generation.domain.QuestionGeneration
import com.examhelper.api.question_generation.port.outbound.GeneratedQuestionQueryPort
import org.springframework.stereotype.Component

// 중간에 끊긴 생성을 종료 상태로 만든다. 이미 저장된 문항이 있으면 버리지 않고 부분 성공으로 처리한다
@Component
class InterruptedGenerationSettler(
    private val generatedQuestionQueryPort: GeneratedQuestionQueryPort,
    private val writer: QuestionGenerationWriter,
) {
    fun settle(generation: QuestionGeneration, failureReason: String) {
        val successCount = generatedQuestionQueryPort.findQuestionIds(generation.id).size

        if (successCount == 0) {
            generation.fail(failureReason)
        } else {
            generation.complete(
                successCount = successCount,
                failureCount = generation.request.quantity - successCount,
            )
        }

        writer.saveAndPublish(generation)
    }
}
