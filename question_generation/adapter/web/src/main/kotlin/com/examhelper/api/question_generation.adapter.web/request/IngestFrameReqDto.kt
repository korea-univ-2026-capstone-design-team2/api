package com.examhelper.api.question_generation.adapter.web.request

import com.examhelper.api.question_generation.adapter.web.frame.FrameDocumentDto
import com.examhelper.api.question_generation.port.inbound.command.IngestFrameCommand
import jakarta.validation.constraints.NotEmpty

data class IngestFrameReqDto(
    @field:NotEmpty(message = "frames는 비어 있을 수 없습니다")
    val frames: List<FrameDocumentDto>
) {
    fun toCommand(): IngestFrameCommand =
        IngestFrameCommand(frames.map { it.toDocument() })
}
