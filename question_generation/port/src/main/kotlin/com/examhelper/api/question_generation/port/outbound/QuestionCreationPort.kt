package com.examhelper.api.question_generation.port.outbound

import com.examhelper.api.question_generation.port.outbound.command.QuestionCreationCommand
import com.examhelper.api.question_generation.port.outbound.result.QuestionCreationResult

interface QuestionCreationPort {
    // 호출자의 트랜잭션에 참여해야 하므로 suspend가 아니다 (스레드가 바뀌면 트랜잭션이 끊긴다)
    fun create(command: QuestionCreationCommand): QuestionCreationResult
}
