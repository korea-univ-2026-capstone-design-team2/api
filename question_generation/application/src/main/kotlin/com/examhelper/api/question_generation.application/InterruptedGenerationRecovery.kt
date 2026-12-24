package com.examhelper.api.question_generation.application

import com.examhelper.api.question_generation.port.outbound.QuestionGenerationStore
import mu.KotlinLogging
import org.springframework.context.event.ContextRefreshedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.time.Instant

// 생성 작업은 메모리에서만 실행되므로, 기동 전에 만들어진 PENDING은 다시 진행되지 않는다.
// 앱 인스턴스가 하나라는 전제다. 여러 대를 띄우면 다른 인스턴스가 처리 중인 생성까지 종료시킨다.
@Component
class InterruptedGenerationRecovery(
    private val questionGenerationStore: QuestionGenerationStore,
    private val settler: InterruptedGenerationSettler,
) {
    private val logger = KotlinLogging.logger {}
    private val startedAt = Instant.now()

    @EventListener(ContextRefreshedEvent::class)
    fun recover() {
        // 복구에 실패해도 기동은 계속한다. 남은 것은 다음 기동 때 다시 시도한다
        val interrupted = try {
            questionGenerationStore.findPendingCreatedBefore(startedAt)
        } catch (e: Exception) {
            logger.error(e) { "중단된 문제 생성 조회 실패" }
            return
        }

        interrupted.forEach { generation ->
            try {
                settler.settle(generation, "서버가 재시작되어 문제 생성이 중단되었습니다.")
                logger.warn { "중단된 문제 생성 정리: generationId=${generation.id}" }
            } catch (e: Exception) {
                logger.error(e) { "중단된 문제 생성 정리 실패: generationId=${generation.id}" }
            }
        }
    }
}
