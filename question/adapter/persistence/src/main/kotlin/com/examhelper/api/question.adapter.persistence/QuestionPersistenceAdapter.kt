package com.examhelper.api.question.adapter.persistence

import com.examhelper.api.kernel.identifier.QuestionGenerationId
import com.examhelper.api.kernel.identifier.QuestionId
import com.examhelper.api.question.domain.Question
import com.examhelper.api.question.port.outbound.QuestionStore
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class QuestionPersistenceAdapter(
    private val jpaStore: QuestionJpaStore,
    private val jdbcClient: JdbcClient,
): QuestionStore {
    override fun save(question: Question) {
        val entity = QuestionEntity.fromDomain(question)
        jpaStore.save(entity)
    }

    override fun saveAll(questions: List<Question>) {
        val entities = questions.map(QuestionEntity::fromDomain)
        jpaStore.saveAll(entities)
    }

    override fun loadById(id: QuestionId): Question? {
        return jpaStore.findById(id.value).orElse(null)?.toDomain()
    }

    // SSE 구독에서 호출한다. JPA로 조회하면 open-in-view가 응답이 끝날 때까지 커넥션을 잡고 있다.
    override fun findIdsByGenerationId(generationId: QuestionGenerationId): List<QuestionId> =
        jdbcClient.sql("SELECT id FROM questions WHERE generation_id = ? ORDER BY id")
            .param(generationId.value)
            .query(Long::class.java)
            .list()
            .map { QuestionId(it!!) }
}
