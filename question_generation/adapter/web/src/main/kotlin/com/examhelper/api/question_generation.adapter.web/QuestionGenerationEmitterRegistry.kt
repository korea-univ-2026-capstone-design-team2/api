package com.examhelper.api.question_generation.adapter.web

import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Component
class QuestionGenerationEmitterRegistry {
    private val subscriptions = ConcurrentHashMap<Long, Subscription>()

    // 구독을 먼저 등록한 뒤 저장된 상태를 읽어 보낸다. 그 사이의 알림은 모아 두었다가 뒤에 보내므로
    // 빠지지 않는다. 대신 같은 문항이 두 번 갈 수 있어 클라이언트는 questionId로 중복을 걸러야 한다.
    fun connect(
        generationId: Long,
        snapshot: () -> List<QuestionGenerationSseMessage>,
    ): SseEmitter {
        val emitter = SseEmitter(60 * 60 * 1000L)
        val subscription = Subscription(generationId, emitter)

        // 재연결로 교체된 뒤에 이전 연결의 콜백이 와도 새 구독은 지우지 않는다
        emitter.onCompletion { subscriptions.remove(generationId, subscription) }
        emitter.onTimeout { subscriptions.remove(generationId, subscription) }
        emitter.onError { subscriptions.remove(generationId, subscription) }

        subscriptions.put(generationId, subscription)?.close()

        try {
            subscription.replay(snapshot())
        } catch (e: Exception) {
            subscriptions.remove(generationId, subscription)
            throw e
        }

        return emitter
    }

    fun send(
        generationId: Long,
        message: QuestionGenerationSseMessage,
    ) {
        subscriptions[generationId]?.publish(message)
    }

    private inner class Subscription(
        private val generationId: Long,
        private val emitter: SseEmitter,
    ) {
        private val lock = ReentrantLock()

        // null이 아니면 재전송 중이라는 뜻이다
        private var pending: MutableList<QuestionGenerationSseMessage>? = mutableListOf()

        @Volatile
        private var closed = false

        // 재전송 중에는 알림을 보내는 쪽(생성 스레드)을 기다리게 하지 않는다
        fun publish(message: QuestionGenerationSseMessage) = lock.withLock {
            pending?.add(message) ?: write(message)
        }

        fun replay(messages: List<QuestionGenerationSseMessage>) {
            messages.forEach { write(it) }

            lock.withLock {
                pending?.forEach { write(it) }
                pending = null
            }
        }

        fun close() {
            closed = true
            subscriptions.remove(generationId, this)
            runCatching { emitter.complete() }
        }

        private fun write(message: QuestionGenerationSseMessage) {
            if (closed) return

            try {
                emitter.send(
                    SseEmitter.event()
                        .name(message.name)
                        .data(message.data)
                )
                if (message.terminal) close()
            } catch (_: Exception) {
                closed = true
                subscriptions.remove(generationId, this)
            }
        }
    }
}
