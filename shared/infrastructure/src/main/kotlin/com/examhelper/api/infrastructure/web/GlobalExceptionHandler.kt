package com.examhelper.api.infrastructure.web

import com.examhelper.api.kernel.core.exception.DomainBusinessException
import com.examhelper.api.kernel.core.exception.DomainAssertionException
import mu.KotlinLogging
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.ErrorResponse
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

@RestControllerAdvice
class GlobalExceptionHandler : ResponseEntityExceptionHandler() {
    private val log = KotlinLogging.logger {  }

    // 검증·바인딩·경로 오류 같은 스프링 MVC 예외는 원래의 상태 코드를 유지하고 본문 형식만 맞춘다
    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> {
        if (statusCode.is5xxServerError) {
            log.error("[요청 처리 실패]", ex)
            return failure(statusCode, headers, "INTERNAL_ERROR", "서버 내부 오류가 발생했습니다")
        }

        val detail = ((body as? ProblemDetail) ?: (ex as? ErrorResponse)?.body)?.detail
        val code = HttpStatus.resolve(statusCode.value())?.name ?: "BAD_REQUEST"

        return failure(statusCode, headers, code, detail ?: "잘못된 요청입니다")
    }

    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> {
        val message = ex.bindingResult.allErrors.mapNotNull { it.defaultMessage }.joinToString()

        return failure(status, headers, "BAD_REQUEST", message)
    }

    private fun failure(
        status: HttpStatusCode,
        headers: HttpHeaders,
        code: String,
        message: String,
    ): ResponseEntity<Any> =
        ResponseEntity
            .status(status)
            .headers(headers)
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.Failure(code = code, message = message))

    @ExceptionHandler(DomainBusinessException::class)
    fun handleBusiness(e: DomainBusinessException): ResponseEntity<ApiResponse.Failure> {
        return ResponseEntity
            .status(ErrorStatusHttpMapper.toHttpStatus(e.status))
            // SSE 요청(Accept: text/event-stream)에도 오류 본문을 쓸 수 있도록 타입을 고정한다
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.Failure(code = e.code, message = e.message))
    }

    @ExceptionHandler(DomainAssertionException::class)
    fun handleAssertion(e: DomainAssertionException): ResponseEntity<ApiResponse.Failure> {
        log.error("[도메인 불변식 위반] code=${e.code}, message=${e.message}", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ApiResponse.Failure(code = "INTERNAL_ERROR", message = "서버 내부 오류가 발생했습니다"))
    }

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ApiResponse.Failure> {
        log.error("[예상치 못한 예외]", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ApiResponse.Failure(code = "INTERNAL_ERROR", message = "서버 내부 오류가 발생했습니다"))
    }
}
