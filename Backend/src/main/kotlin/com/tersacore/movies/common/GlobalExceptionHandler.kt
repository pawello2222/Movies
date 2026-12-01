package com.tersacore.movies.common

import java.net.URI
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.beans.TypeMismatchException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.validation.method.ParameterErrors
import org.springframework.validation.method.ParameterValidationResult
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import tools.jackson.core.JacksonException
import tools.jackson.databind.exc.InvalidNullException
import tools.jackson.databind.exc.MismatchedInputException

/**
 * Turns every error into an RFC 9457 problem (`application/problem+json`).
 *
 * Spring MVC exceptions and [org.springframework.web.ErrorResponseException]s (used by the feature packages) are
 * handled by the base class. Validation failures are overridden here to list each invalid field in `errors`, and
 * every problem gets the request path as its `instance`.
 */
@RestControllerAdvice
class GlobalExceptionHandler : ResponseEntityExceptionHandler() {

    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val violations = ex.bindingResult.fieldErrors.map { FieldViolation(it.field, it.defaultMessage ?: INVALID) }
        return validationProblem(ex, violations, headers, request)
    }

    override fun handleHandlerMethodValidationException(
        ex: HandlerMethodValidationException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? =
        validationProblem(ex, ex.parameterValidationResults.flatMap(::toViolations), headers, request)

    override fun handleTypeMismatch(
        ex: TypeMismatchException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val name = (ex as? MethodArgumentTypeMismatchException)?.name ?: ex.propertyName ?: VALUE
        val violation = FieldViolation(name, expectedTypeMessage(ex.requiredType))
        return validationProblem(ex, listOf(violation), headers, request)
    }

    override fun handleMissingServletRequestParameter(
        ex: MissingServletRequestParameterException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? =
        validationProblem(ex, listOf(FieldViolation(ex.parameterName, REQUIRED_MESSAGE)), headers, request)

    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val cause = ex.cause as? JacksonException
        val field = cause?.path
            ?.mapNotNull { it.propertyName }
            ?.joinToString(".")
            ?.takeIf { it.isNotEmpty() }
        val message = when (cause) {
            // Kotlin reports a missing or null value for a non-null property as InvalidNullException.
            is InvalidNullException -> REQUIRED_MESSAGE

            is MismatchedInputException -> expectedTypeMessage(cause.targetType)

            else -> INVALID
        }
        val violations = field?.let { listOf(FieldViolation(it, message)) }.orEmpty()
        val body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "The request body is missing or malformed.")
            .apply { setProperty(ERRORS_PROPERTY, violations) }
        return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request)
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception, request: WebRequest): ResponseEntity<Any>? {
        log.error("Unhandled exception while processing {}", request.getDescription(false), ex)
        val body = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.")
        return handleExceptionInternal(ex, body, HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request)
    }

    override fun createResponseEntity(
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> {
        if (body is ProblemDetail && body.instance == null && request is ServletWebRequest) {
            body.instance = URI.create(request.request.requestURI)
        }
        return super.createResponseEntity(body, headers, statusCode, request)
    }

    private fun validationProblem(
        ex: Exception,
        violations: List<FieldViolation>,
        headers: HttpHeaders,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "One or more values are invalid.")
            .apply { setProperty(ERRORS_PROPERTY, violations) }
        return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request)
    }

    private fun toViolations(result: ParameterValidationResult): List<FieldViolation> = if (result is ParameterErrors) {
        result.fieldErrors.map { FieldViolation(it.field, it.defaultMessage ?: INVALID) }
    } else {
        val name = result.methodParameter.parameterName ?: VALUE
        result.resolvableErrors.map { FieldViolation(name, it.defaultMessage ?: INVALID) }
    }

    private fun expectedTypeMessage(type: Class<*>?): String = when {
        type == null -> INVALID

        type.isAnnotationPresent(InvalidValueMessage::class.java) ->
            type.getAnnotation(InvalidValueMessage::class.java).value

        type.isEnum -> "must be one of: ${type.enumConstants.joinToString(", ")}"

        type == UUID::class.java -> "must be a valid UUID"

        type == Int::class.java || type == Int::class.javaObjectType -> "must be an integer"

        else -> INVALID
    }

    private companion object {
        val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)
        const val INVALID = "is invalid"
        const val VALUE = "value"
    }
}
