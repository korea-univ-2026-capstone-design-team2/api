package com.examhelper.api.question_generation.adapter.ai.metrics

import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import org.springframework.stereotype.Component

@Component
class LlmGenerationMetrics(
    private val meterRegistry: MeterRegistry,
) {
    val generationTimer: Timer =
        Timer.builder("llm.generate.duration")
            .description("LLM generation latency")
            .publishPercentileHistogram()
            .register(meterRegistry)

    private val attemptTokens = Counter.builder("llm.generation.attempt.tokens")
        .description("Total tokens consumed by LLM generation attempts")
        .register(meterRegistry)

    private val missingUsageAttempts = Counter.builder("llm.generation.attempt.usage.missing")
        .description("Completed LLM streaming attempts without valid token usage metadata")
        .register(meterRegistry)

    fun startGeneration(): GenerationMeasurement {
        val sample = Timer.start(meterRegistry)

        return GenerationMeasurement { sample.stop(generationTimer) }
    }

    fun recordAttemptUsage(
        totalTokens: Int?,
        streamCompleted: Boolean
    ) {
        if (totalTokens != null && totalTokens > 0) {
            attemptTokens.increment(totalTokens.toDouble())
            return
        }

        if (streamCompleted) missingUsageAttempts.increment()
    }

    fun interface GenerationMeasurement {
        fun stop()
    }
}
