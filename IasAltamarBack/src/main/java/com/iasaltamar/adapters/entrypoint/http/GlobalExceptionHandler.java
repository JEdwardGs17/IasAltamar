package com.iasaltamar.adapters.entrypoint.http;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.iasaltamar.core.domain.errors.IdempotencyConflictException;
import com.iasaltamar.core.domain.errors.UnauthorizedAccountException;
import io.r2dbc.spi.R2dbcTimeoutException;
import io.r2dbc.spi.R2dbcTransientException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;

import java.util.List;
import java.util.concurrent.TimeoutException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String INVALID_FORMAT = "El valor no tiene el formato esperado.";

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidRequestException ex) {
        return ApiError.INVALID_DATA.toResponse(ex.getFields());
    }

    /** Unreadable body: malformed JSON or a value of the wrong type, such as "monto": 2500.5. */
    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableInput(ServerWebInputException ex) {
        return ApiError.INVALID_DATA.toResponse(invalidField(ex));
    }

    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthenticated(UnauthenticatedException ex) {
        return ApiError.UNAUTHENTICATED.toResponse();
    }

    @ExceptionHandler(UnauthorizedAccountException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorizedAccount(UnauthorizedAccountException ex) {
        return ApiError.UNAUTHORIZED_ACCOUNT.toResponse();
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
        return ApiError.IDEMPOTENCY_CONFLICT.toResponse();
    }

    /** Method not allowed, unsupported media type and similar framework errors keep their status. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatus(ResponseStatusException ex) {
        return ApiError.UNSUPPORTED_REQUEST.toResponse(HttpStatus.valueOf(ex.getStatusCode().value()), List.of());
    }

    /**
     * Pool exhausted, lock or statement timeout: the request was not applied and can be retried with
     * the same Idempotency-Key. Anything else is an unexpected error.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        if (isTransient(ex)) {
            log.warn("Transient failure, client may retry: {}", ex.toString());
            ResponseEntity<ErrorResponse> response = ApiError.SERVICE_UNAVAILABLE.toResponse();
            return ResponseEntity.status(response.getStatusCode())
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .body(response.getBody());
        }
        log.error("Unexpected error", ex);
        return ApiError.INTERNAL_ERROR.toResponse();
    }

    private static List<ErrorResponse.FieldError> invalidField(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
                String field = mapping.getPath().get(mapping.getPath().size() - 1).getFieldName();
                return List.of(new ErrorResponse.FieldError(field, INVALID_FORMAT));
            }
        }
        return List.of(new ErrorResponse.FieldError("cuerpo", "El cuerpo debe ser un JSON válido."));
    }

    private static boolean isTransient(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof TransientDataAccessException
                    || cause instanceof R2dbcTransientException
                    || cause instanceof R2dbcTimeoutException
                    || cause instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }
}
