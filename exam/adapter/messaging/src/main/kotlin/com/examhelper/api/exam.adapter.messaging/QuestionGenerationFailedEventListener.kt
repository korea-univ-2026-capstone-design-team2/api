package com.examhelper.api.exam.adapter.messaging

import com.examhelper.api.exam.adapter.messaging.message.QuestionGenerationFailedMessage
import com.examhelper.api.exam.domain.exception.ExamAssertionException
import com.examhelper.api.exam.domain.exception.ExamException
import com.examhelper.api.exam.port.inbound.FailExamGenerationUseCase
import com.examhelper.api.exam.port.inbound.command.FailExamGenerationCommand
import com.examhelper.api.infrastructure.message.KafkaMessageDeserializer
import com.examhelper.api.kernel.identifier.QuestionGenerationId
import mu.KotlinLogging
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.Acknowledgment
import org.springframework.stereotype.Component

@Component
class QuestionGenerationFailedEventListener(
    private val failExamGenerationUseCase: FailExamGenerationUseCase,
    private val deserializer: KafkaMessageDeserializer,
) {
    private val logger = KotlinLogging.logger {}

    @KafkaListener(
        topics = ["psat.question-generation.failed"],
        groupId = "examhelper-consumer-group",
    )
    fun handle(
        record: ConsumerRecord<String, String>,
        ack: Acknowledgment,
    ) {
        runCatching {
            val message = deserializer.deserialize(record.value(), QuestionGenerationFailedMessage::class.java)

            failExamGenerationUseCase.execute(message.toCommand())

            ack.acknowledge()
        }.onFailure { ex ->
            when (ex) {
                is ExamAssertionException -> {
                    logger.error(ex) {
                        "Permanent failure(QuestionGenerationFailedEvent), skipping retry: key=${record.key()}"
                    }
                    ack.acknowledge()
                }
                is ExamException -> {
                    logger.error(ex) {
                        "Exam not found(QuestionGenerationFailedEvent), skipping retry: key=${record.key()}"
                    }
                    ack.acknowledge()
                }
                else -> {
                    logger.error(ex) { "Failed(QuestionGenerationFailedEvent), will retry: key=${record.key()}" }
                    throw ex
                }
            }
        }
    }

    private fun QuestionGenerationFailedMessage.toCommand() =
        FailExamGenerationCommand(
            generationId = QuestionGenerationId(generationId),
            reason = reason,
        )
}
