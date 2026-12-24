package com.examhelper.api.exam.port.inbound

import com.examhelper.api.exam.port.inbound.command.FailExamGenerationCommand

interface FailExamGenerationUseCase {
    fun execute(command: FailExamGenerationCommand)
}
