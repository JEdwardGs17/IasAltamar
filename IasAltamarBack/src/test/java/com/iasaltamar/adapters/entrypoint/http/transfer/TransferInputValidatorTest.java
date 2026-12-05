package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.adapters.entrypoint.http.error.ApiError;
import com.iasaltamar.adapters.entrypoint.http.error.ApiException;
import com.iasaltamar.adapters.entrypoint.http.error.ErrorResponse.InvalidField;
import com.iasaltamar.core.domain.model.TransferRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TransferInputValidatorTest {

    private static final String KEY = "0b6c1e5a-8a4f-4f43-9b8e-2f3d4c5b6a71";

    private final TransferInputValidator validator = new TransferInputValidator();

    @Test
    void validRequestBecomesADomainRequest() {
        TransferRequest request = validator.toTransferRequest("C-1001", KEY,
                new TransferDto.Request("4570018821", "4570033307", 250_000L, "Arriendo diciembre"));

        assertThat(request).isEqualTo(new TransferRequest("C-1001", UUID.fromString(KEY), "4570018821",
                "4570033307", 250_000, "Arriendo diciembre"));
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        ApiException error = invalid(null,
                new TransferDto.Request("45700188", "abcdefghij", 999L, "x".repeat(61)));

        assertThat(error.getFields()).extracting(InvalidField::field)
                .containsExactly("Idempotency-Key", "cuentaOrigen", "cuentaDestino", "monto", "descripcion");
    }

    @ParameterizedTest
    @ValueSource(longs = {999, 3_000_001, 0, -1_000})
    void rejectsAmountsOutsideTheTransferRange(long amount) {
        assertThat(invalid(KEY, body(amount, null)).getFields())
                .extracting(InvalidField::field).containsExactly("monto");
    }

    @ParameterizedTest
    @ValueSource(longs = {1_000, 3_000_000})
    void acceptsTheRangeLimits(long amount) {
        assertThat(validator.toTransferRequest("C-1001", KEY, body(amount, null)).amount()).isEqualTo(amount);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Arriendo\ndiciembre", "Arriendo\u0000", "\tArriendo", "Arriendo\u0085"})
    void rejectsDescriptionsWithControlCharacters(String description) {
        assertThat(invalid(KEY, body(250_000, description)).getFields())
                .extracting(InvalidField::field).containsExactly("descripcion");
    }

    @Test
    void trimsTheDescriptionAndTreatsBlankAsAbsent() {
        assertThat(validator.toTransferRequest("C-1001", KEY, body(250_000, "  Arriendo  ")).description())
                .isEqualTo("Arriendo");
        assertThat(validator.toTransferRequest("C-1001", KEY, body(250_000, "   ")).description()).isNull();
    }

    @Test
    void acceptsSixtyCharactersOfDescription() {
        assertThat(validator.toTransferRequest("C-1001", KEY, body(250_000, "á".repeat(60))).description())
                .hasSize(60);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "1-1-1-1-1", ""})
    void requiresAnIdempotencyKeyInUuidFormat(String key) {
        assertThat(invalid(key, body(250_000, null)).getFields())
                .extracting(InvalidField::field).containsExactly("Idempotency-Key");
    }

    @Test
    void requiresABody() {
        assertThat(invalid(KEY, null).getFields()).extracting(InvalidField::field).containsExactly("cuerpo");
    }

    private ApiException invalid(String key, TransferDto.Request body) {
        ApiException error = catchThrowableOfType(ApiException.class,
                () -> validator.toTransferRequest("C-1001", key, body));
        assertThat(error.getError()).isEqualTo(ApiError.INVALID_DATA);
        return error;
    }

    private static TransferDto.Request body(long amount, String description) {
        return new TransferDto.Request("4570018821", "4570033307", amount, description);
    }
}
