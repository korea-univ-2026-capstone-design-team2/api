package com.examhelper.api.question_generation.port.outbound

import com.examhelper.api.question_generation.port.outbound.command.LlmGenerationCommand
import com.examhelper.api.question_generation.port.outbound.result.LlmGenerationResult
import com.examhelper.api.question_generation.port.outbound.result.LlmTokenUsageResult

interface LlmGenerationPort {
    // onUsage는 응답 검증에 실패한 시도까지, 토큰을 소비한 시도마다 한 번씩 호출된다
    suspend fun generate(
        command: LlmGenerationCommand,
        onUsage: (LlmTokenUsageResult) -> Unit,
    ): LlmGenerationResult
}
