package com.examhelper.api.exam.adapter.web.dto.request

import com.examhelper.api.exam.port.inbound.command.GenerateExamCommand
import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.kernel.type.DifficultyLevel
import com.examhelper.api.kernel.type.QuestionSubType
import com.examhelper.api.kernel.type.QuestionType
import com.examhelper.api.kernel.type.Subject
import com.examhelper.api.kernel.type.TopicCategory
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

data class GenerateExamReqDto(
    @field:Size(max = 200, message = "title은 200자 이하여야 합니다")
    @Schema(description = "시험지 제목", example = "2025 언어논리 실전 모의고사")
    val title: String,

    @Schema(description = "과목", example = "VERBAL_LOGIC")
    val subject: Subject,

    @Schema(description = "문제 유형", example = "READING")
    val questionType: QuestionType,

    @Schema(description = "문제 세부 유형 (선택)")
    val questionSubType: QuestionSubType?,

    @Schema(description = "난이도", example = "MEDIUM")
    val difficulty: DifficultyLevel,

    @Schema(description = "주제 카테고리", example = "POLITICS")
    val topicCategory: TopicCategory,

    @field:Size(max = 100, message = "topicKeyword는 100자 이하여야 합니다")
    @Schema(description = "주제 키워드 (선택)", example = "선거제도")
    val topicKeyword: String?,

    @field:Size(max = 500, message = "topicDescription은 500자 이하여야 합니다")
    @Schema(description = "주제 설명 (선택)", example = "비례대표제와 다수대표제의 장단점 비교")
    val topicDescription: String?,

    // 0은 문항 없이 만드는 빈 시험이다. 상한은 문항 생성의 최대 수량과 같다
    @field:Min(value = 0, message = "targetQuestionCount는 0 이상이어야 합니다")
    @field:Max(value = 10, message = "targetQuestionCount는 10 이하여야 합니다")
    @Schema(description = "생성할 문항 수", example = "5")
    val targetQuestionCount: Int,

    @Schema(description = "RAG 프레임 검색 수", example = "3", defaultValue = "3")
    val frameSearchTopK: Int = 3,
) {
    @get:AssertTrue(message = "questionSubType은 READING 유형에서만 지정할 수 있습니다")
    @get:Schema(hidden = true)
    val isSubTypeAllowed: Boolean
        get() = questionSubType == null || questionType == QuestionType.READING

    fun toCommand(memberId: Long): GenerateExamCommand =
        GenerateExamCommand(
            memberId = MemberId(memberId),
            title = title,
            subject = subject,
            questionType = questionType,
            questionSubType = questionSubType,
            difficulty = difficulty,
            topicCategory = topicCategory,
            topicKeyword = topicKeyword,
            topicDescription = topicDescription,
            targetQuestionCount = targetQuestionCount,
            frameSearchTopK = frameSearchTopK,
        )
}
