package com.iasaltamar.adapters.entrypoint.http.error;

import com.iasaltamar.core.domain.errors.BusinessError;
import com.iasaltamar.core.domain.model.RejectionReason;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Error catalog of the API contract: code, HTTP status and the message shown to the customer.
 * Core errors are translated here with exhaustive switches, so a new core error does not compile
 * until it has a contract code.
 */
public enum ApiError {

    INVALID_DATA("DATOS_INVALIDOS", HttpStatus.BAD_REQUEST, "La solicitud tiene datos inválidos."),
    UNAUTHENTICATED("NO_AUTENTICADO", HttpStatus.UNAUTHORIZED, "La sesión no es válida."),
    UNAUTHORIZED_ACCOUNT("CUENTA_NO_AUTORIZADA", HttpStatus.FORBIDDEN,
            "La cuenta no pertenece al cliente autenticado."),
    IDEMPOTENCY_CONFLICT("IDEMPOTENCIA_CONFLICTO", HttpStatus.CONFLICT,
            "La clave de idempotencia ya se usó con una solicitud diferente."),
    SAME_ACCOUNT("MISMA_CUENTA", HttpStatus.UNPROCESSABLE_ENTITY,
            "La cuenta de destino debe ser diferente a la de origen."),
    SOURCE_ACCOUNT_UNAVAILABLE("CUENTA_ORIGEN_NO_DISPONIBLE", HttpStatus.UNPROCESSABLE_ENTITY,
            "La cuenta de origen no está disponible."),
    DESTINATION_ACCOUNT_UNAVAILABLE("CUENTA_DESTINO_NO_DISPONIBLE", HttpStatus.UNPROCESSABLE_ENTITY,
            "La cuenta de destino no está disponible."),
    INSUFFICIENT_BALANCE("SALDO_INSUFICIENTE", HttpStatus.UNPROCESSABLE_ENTITY,
            "El saldo de la cuenta de origen no es suficiente."),
    DAILY_LIMIT_EXCEEDED("LIMITE_DIARIO_EXCEDIDO", HttpStatus.UNPROCESSABLE_ENTITY,
            "La transferencia supera el límite diario de COP 5.000.000."),
    UNSUPPORTED_REQUEST("SOLICITUD_NO_SOPORTADA", HttpStatus.BAD_REQUEST, "La solicitud no es soportada."),
    SERVICE_UNAVAILABLE("SERVICIO_NO_DISPONIBLE", HttpStatus.SERVICE_UNAVAILABLE,
            "El servicio no está disponible en este momento. Intenta de nuevo."),
    INTERNAL_ERROR("ERROR_INTERNO", HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error inesperado.");

    private final String code;
    private final HttpStatus status;
    private final String message;

    ApiError(String code, HttpStatus status, String message) {
        this.code = code;
        this.status = status;
        this.message = message;
    }

    public static ApiError from(BusinessError error) {
        return switch (error) {
            case UNAUTHORIZED_ACCOUNT -> UNAUTHORIZED_ACCOUNT;
            case IDEMPOTENCY_CONFLICT -> IDEMPOTENCY_CONFLICT;
        };
    }

    public static ApiError from(RejectionReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> SAME_ACCOUNT;
            case SOURCE_ACCOUNT_UNAVAILABLE -> SOURCE_ACCOUNT_UNAVAILABLE;
            case DESTINATION_ACCOUNT_UNAVAILABLE -> DESTINATION_ACCOUNT_UNAVAILABLE;
            case INSUFFICIENT_BALANCE -> INSUFFICIENT_BALANCE;
            case DAILY_LIMIT_EXCEEDED -> DAILY_LIMIT_EXCEEDED;
        };
    }

    public HttpStatus status() {
        return status;
    }

    public ErrorResponse body(List<ErrorResponse.InvalidField> fields) {
        return new ErrorResponse(code, message, fields);
    }
}
