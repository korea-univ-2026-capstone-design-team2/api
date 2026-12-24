package com.examhelper.api.question_generation.adapter.persistence

import com.examhelper.api.kernel.identifier.MemberId
import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.question_generation.domain.QuestionGeneration
import com.examhelper.api.question_generation.domain.type.QuestionGenerationStatus
import com.examhelper.api.question_generation.port.outbound.QuestionGenerationStore
import com.examhelper.api.question_generation.port.outbound.result.QuestionGenerationState
import org.springframework.jdbc.core.RowMapper
import java.time.Instant
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class QuestionGenerationPersistenceAdapter(
    private val jpaStore: QuestionGenerationJpaStore,
    private val jdbcClient: JdbcClient,
): QuestionGenerationStore {
    override fun save(questionGeneration: QuestionGeneration) {
        val entity = QuestionGenerationEntity.fromDomain(questionGeneration)
        jpaStore.save(entity)
    }

    // SSE 구독에서 호출한다. JPA로 조회하면 open-in-view가 응답이 끝날 때까지(최대 1시간)
    // 커넥션을 잡고 있어 풀이 고갈되므로, 조회 직후 커넥션을 반납하는 JDBC를 사용한다.
    override fun findState(generationId: QuestionGenerationId): QuestionGenerationState? =
        jdbcClient.sql("SELECT member_id, status, quantity, failure_reason FROM question_generations WHERE id = ?")
            .param(generationId.value)
            .query(RowMapper { rs, _ ->
                QuestionGenerationState(
                    ownerId = MemberId(rs.getLong("member_id")),
                    status = QuestionGenerationStatus.valueOf(rs.getString("status")),
                    quantity = rs.getInt("quantity"),
                    failureReason = rs.getString("failure_reason"),
                )
            })
            .optional()
            .orElse(null)

    override fun findPendingCreatedBefore(createdBefore: Instant): List<QuestionGeneration> =
        jpaStore.findAllByStatusAndCreatedAtBefore(QuestionGenerationStatus.PENDING, createdBefore)
            .map { it.toDomain() }
}
