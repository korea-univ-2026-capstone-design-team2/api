package com.examhelper.api.question_generation.application.factory

import com.examhelper.api.kernel.type.DifficultyLevel
import com.examhelper.api.kernel.type.QuestionSubType
import com.examhelper.api.kernel.type.QuestionType
import com.examhelper.api.kernel.type.TopicCategory
import com.examhelper.api.question_generation.domain.vo.QuestionGenerationRequest
import com.examhelper.api.question_generation.domain.vo.QuestionGenerationTopic
import com.examhelper.api.question_generation.port.inbound.command.GenerateQuestionCommand
import org.springframework.stereotype.Component

@Component
class QuestionGenerationRequestFactory {
    fun create(command: GenerateQuestionCommand): QuestionGenerationRequest {
        // 세부 유형만 지정하면 세부 유형을 가질 수 있는 READING으로 정한다
        val questionType = command.questionType
            ?: command.questionSubType?.let { QuestionType.READING }
            ?: QuestionType.entries.random()

        val questionSubType = resolveQuestionSubType(
                questionType = questionType,
                requestedSubType = command.questionSubType
            )

        val difficulty = command.difficulty ?: DifficultyLevel.entries.random()
        val topicCategory = command.topicCategory ?: TopicCategory.entries.random()

        return QuestionGenerationRequest(
            subject = command.subject,
            questionType = questionType,
            questionSubType = questionSubType,
            difficulty = difficulty,
            topic = QuestionGenerationTopic(
                category = topicCategory,
                keyword = command.topicKeyword,
                description = command.topicDescription
            ),
            quantity = command.quantity,
            // 문항 수의 2배를 후보로 검색하되 상한을 넘지 않는다
            frameSearchTopK = (command.quantity * 2).coerceAtMost(QuestionGenerationRequest.MAX_FRAME_SEARCH_TOP_K)
        )
    }

    private fun resolveQuestionSubType(
        questionType: QuestionType,
        requestedSubType: QuestionSubType?
    ): QuestionSubType? {
        if (requestedSubType != null) return requestedSubType

        return questionType.compatibleSubTypes().randomOrNull()
    }
}
