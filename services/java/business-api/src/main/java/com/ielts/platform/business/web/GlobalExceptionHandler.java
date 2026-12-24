package com.ielts.platform.business.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    private static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private static final String MESSAGE_VALIDATION_FAILED = "Request validation failed.";
    private static final String MESSAGE_INVALID_REQUEST = "The request is invalid.";
    private static final String MESSAGE_NOT_FOUND = "Resource not found.";
    private static final String MESSAGE_METHOD_NOT_ALLOWED = "HTTP method not allowed.";
    private static final String MESSAGE_INTERNAL_ERROR = "An unexpected error occurred.";

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<ApiErrorEnvelope> handleValidationException(
            BindException ex,
            HttpServletRequest request
    ) {
        List<ApiError.FieldViolation> details = new ArrayList<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            details.add(new ApiError.FieldViolation(
                    fieldError.getField(),
                    sanitizeReason(fieldError.getDefaultMessage())));
        }
        return build(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, MESSAGE_VALIDATION_FAILED, details, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorEnvelope> handleConstraintViolationException(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        List<ApiError.FieldViolation> details = new ArrayList<>();
        ex.getConstraintViolations().forEach(violation -> details.add(new ApiError.FieldViolation(
                violation.getPropertyPath() == null ? "" : violation.getPropertyPath().toString(),
                sanitizeReason(violation.getMessage()))));
        return build(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, MESSAGE_VALIDATION_FAILED, details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorEnvelope> handleHandlerMethodValidation(
            HandlerMethodValidationException ex,
            HttpServletRequest request
    ) {
        List<ApiError.FieldViolation> details = new ArrayList<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String parameterName = result.getMethodParameter().getParameterName();
            String field = parameterName == null || parameterName.isBlank() ? "request" : parameterName;
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                details.add(new ApiError.FieldViolation(field, sanitizeReason(error.getDefaultMessage())));
            }
        }
        return build(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, MESSAGE_VALIDATION_FAILED, details, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorEnvelope> handleUnreadableMessage(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return build(
                HttpStatus.BAD_REQUEST,
                VALIDATION_ERROR,
                "Request body is not valid JSON.",
                List.of(),
                request
        );
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiErrorEnvelope> handleNotFound(Exception ex, HttpServletRequest request) {
        return buildFromErrorResponse((ErrorResponse) ex, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorEnvelope> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request
    ) {
        return buildFromErrorResponse(ex, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorEnvelope> handleMethodArgumentTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        String field = ex.getName() == null || ex.getName().isBlank() ? "request" : ex.getName();
        List<ApiError.FieldViolation> details = List.of(new ApiError.FieldViolation(field, "Invalid value."));
        return build(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, MESSAGE_VALIDATION_FAILED, details, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorEnvelope> handleUnexpectedException(Exception ex, HttpServletRequest request) {
        if (ex instanceof ErrorResponse errorResponse) {
            return buildFromErrorResponse(errorResponse, request);
        }
        LOGGER.error("unhandled_exception", ex);
        return build(
                HttpStatus.INTERNAL_SERVER_ERROR,
                INTERNAL_ERROR,
                MESSAGE_INTERNAL_ERROR,
                List.of(),
                request
        );
    }

    private static ResponseEntity<ApiErrorEnvelope> buildFromErrorResponse(
            ErrorResponse errorResponse,
            HttpServletRequest request
    ) {
        HttpStatusCode status = errorResponse.getStatusCode();
        int value = status.value();
        if (status.is5xxServerError()) {
            if (errorResponse instanceof Throwable throwable) {
                LOGGER.error("framework_error_response_5xx", throwable);
            } else {
                LOGGER.error("framework_error_response_5xx", "status={}", value);
            }
            return build(HttpStatusCode.valueOf(value), INTERNAL_ERROR, MESSAGE_INTERNAL_ERROR, List.of(), request);
        }
        if (value == HttpStatus.NOT_FOUND.value()) {
            return build(HttpStatus.NOT_FOUND, NOT_FOUND, MESSAGE_NOT_FOUND, List.of(), request);
        }
        if (value == HttpStatus.METHOD_NOT_ALLOWED.value()) {
            return build(HttpStatus.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED, MESSAGE_METHOD_NOT_ALLOWED, List.of(), request);
        }
        if (status.is4xxClientError()) {
            return build(HttpStatusCode.valueOf(value), VALIDATION_ERROR, MESSAGE_INVALID_REQUEST, List.of(), request);
        }
        return build(HttpStatusCode.valueOf(value), INTERNAL_ERROR, MESSAGE_INTERNAL_ERROR, List.of(), request);
    }

    private static ResponseEntity<ApiErrorEnvelope> build(
            HttpStatusCode status,
            String code,
            String message,
            List<ApiError.FieldViolation> details,
            HttpServletRequest request
    ) {
        ApiError error = new ApiError(
                code,
                message,
                details == null ? List.of() : List.copyOf(details),
                TraceIdSupport.currentTraceId(request)
        );
        return ResponseEntity.status(status).body(new ApiErrorEnvelope(error));
    }

    private static String sanitizeReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return "Invalid value.";
        }
        if (reason.contains("Exception") || reason.contains("java.") || reason.contains("at com.")) {
            return "Invalid value.";
        }
        return reason;
    }
}
