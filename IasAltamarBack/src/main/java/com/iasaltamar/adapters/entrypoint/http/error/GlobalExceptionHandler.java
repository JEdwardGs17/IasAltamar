package com.iasaltamar.adapters.entrypoint.http.error;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.iasaltamar.core.domain.errors.BusinessException;
import io.r2dbc.spi.R2dbcTimeoutException;
import io.r2dbc.spi.R2dbcTransientException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;

import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * Translates every failure into the error format of the contract.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException ex) {
        return respond(ex.getError(), ex.getFields());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
        return respond(ApiError.from(ex.getError()), List.of());
    }

    /** Unreadable body: malformed JSON or a value of the wrong type, such as "monto": 2500.5. */
    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(ServerWebInputException ex) {
        return respond(ApiError.INVALID_DATA, List.of(invalidField(ex)));
    }

    /** Unknown route, method not allowed, unsupported media type: the framework status is kept. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(ApiError.UNSUPPORTED_REQUEST.body(List.of()));
    }

    /**
     * Pool exhausted, lock or statement timeout: nothing was applied, so the client may retry with the
     * same Idempotency-Key. Anything else is unexpected and never exposes internal details.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        if (isTransient(ex)) {
            log.warn("Transient failure, the client may retry: {}", ex.toString());
            return ResponseEntity.status(ApiError.SERVICE_UNAVAILABLE.status())
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .body(ApiError.SERVICE_UNAVAILABLE.body(List.of()));
        }
        log.error("Unexpected error", ex);
        return respond(ApiError.INTERNAL_ERROR, List.of());
    }

    private static ResponseEntity<ErrorResponse> respond(ApiError error, List<ErrorResponse.InvalidField> fields) {
        return ResponseEntity.status(error.status()).body(error.body(fields));
    }

    private static ErrorResponse.InvalidField invalidField(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
                String field = mapping.getPath().get(mapping.getPath().size() - 1).getFieldName();
                return new ErrorResponse.InvalidField(field, "El valor no tiene el formato esperado.");
            }
        }
        return new ErrorResponse.InvalidField("cuerpo", "El cuerpo debe ser un JSON válido.");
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
