package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.adapters.entrypoint.http.error.ApiError;
import com.iasaltamar.adapters.entrypoint.http.error.ApiException;
import com.iasaltamar.adapters.entrypoint.http.error.ErrorResponse.InvalidField;
import com.iasaltamar.core.domain.constants.TransferConstants;
import com.iasaltamar.core.domain.model.TransferRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Format rules of the contract (400 DATOS_INVALIDOS). Reports every invalid field at once and turns a
 * valid request into a domain object. The web client applies the same rules with the same messages.
 */
@Component
public class TransferInputValidator {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private static final Pattern ACCOUNT_NUMBER = Pattern.compile(TransferConstants.ACCOUNT_NUMBER_PATTERN);
    private static final Pattern UUID_FORMAT =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern CONTROL_CHARACTER = Pattern.compile("\\p{Cc}");

    public TransferRequest toTransferRequest(String clientId, String idempotencyKey, TransferDto.Request body) {
        List<InvalidField> errors = new ArrayList<>();
        if (idempotencyKey == null || !UUID_FORMAT.matcher(idempotencyKey).matches()) {
            errors.add(new InvalidField(IDEMPOTENCY_KEY, "Debe ser un UUID."));
        }
        if (body == null) {
            errors.add(new InvalidField("cuerpo", "El cuerpo de la solicitud es obligatorio."));
            throw new ApiException(ApiError.INVALID_DATA, errors);
        }
        validateAccount(TransferDto.SOURCE_ACCOUNT, body.sourceAccount(), errors);
        validateAccount(TransferDto.DESTINATION_ACCOUNT, body.destinationAccount(), errors);
        validateAmount(body.amount(), errors);
        String description = normalizeDescription(body.description(), errors);
        if (!errors.isEmpty()) {
            throw new ApiException(ApiError.INVALID_DATA, errors);
        }
        return new TransferRequest(clientId, UUID.fromString(idempotencyKey), body.sourceAccount(),
                body.destinationAccount(), body.amount(), description);
    }

    private static void validateAccount(String field, String value, List<InvalidField> errors) {
        if (value == null || !ACCOUNT_NUMBER.matcher(value).matches()) {
            errors.add(new InvalidField(field, "Debe tener 10 dígitos."));
        }
    }

    private static void validateAmount(Long amount, List<InvalidField> errors) {
        if (amount == null || amount < TransferConstants.MIN_AMOUNT || amount > TransferConstants.MAX_AMOUNT) {
            errors.add(new InvalidField(TransferDto.AMOUNT, "Debe ser un valor entero entre 1.000 y 3.000.000."));
        }
    }

    /**
     * Control characters are checked before trimming, so a trailing line break is rejected rather than
     * silently removed. A blank description is stored as no description.
     */
    private static String normalizeDescription(String description, List<InvalidField> errors) {
        if (description == null) {
            return null;
        }
        if (CONTROL_CHARACTER.matcher(description).find()) {
            errors.add(new InvalidField(TransferDto.DESCRIPTION, "No puede contener caracteres de control."));
            return null;
        }
        String trimmed = description.strip();
        if (trimmed.length() > TransferConstants.DESCRIPTION_MAX_LENGTH) {
            errors.add(new InvalidField(TransferDto.DESCRIPTION, "Debe tener máximo 60 caracteres."));
            return null;
        }
        return trimmed.isEmpty() ? null : trimmed;
    }
}
