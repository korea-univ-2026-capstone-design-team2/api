package com.examhelper.api.question_generation.adapter.persistence

import com.examhelper.api.question_generation.domain.type.QuestionGenerationStatus
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

interface QuestionGenerationJpaStore: JpaRepository<QuestionGenerationEntity, Long> {
    fun findAllByStatusAndCreatedAtBefore(
        status: QuestionGenerationStatus,
        createdAt: Instant,
    ): List<QuestionGenerationEntity>
}
