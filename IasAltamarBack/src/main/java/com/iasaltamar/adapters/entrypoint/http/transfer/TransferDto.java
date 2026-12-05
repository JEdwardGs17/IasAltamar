package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.iasaltamar.core.domain.dto.TransferView;
import com.iasaltamar.core.domain.model.TransferStatus;

import java.time.Instant;

/**
 * HTTP messages of the transfers API. Java names are English; JSON names follow the contract.
 */
public final class TransferDto {

    static final String SOURCE_ACCOUNT = "cuentaOrigen";
    static final String DESTINATION_ACCOUNT = "cuentaDestino";
    static final String AMOUNT = "monto";
    static final String DESCRIPTION = "descripcion";

    private TransferDto() {
    }

    public record Request(
            @JsonProperty(SOURCE_ACCOUNT) String sourceAccount,
            @JsonProperty(DESTINATION_ACCOUNT) String destinationAccount,
            @JsonProperty(AMOUNT) Long amount,
            @JsonProperty(DESCRIPTION) String description
    ) {
    }

    /** Receipt returned by POST (201, or 200 when the intention was already processed). */
    public record Response(
            @JsonProperty("id") String id,
            @JsonProperty("estado") String status,
            @JsonProperty(SOURCE_ACCOUNT) String sourceAccount,
            @JsonProperty(DESTINATION_ACCOUNT) String destinationAccount,
            @JsonProperty(AMOUNT) long amount,
            @JsonProperty("creadaEn") Instant createdAt
    ) {

        public static Response fromDomain(TransferView transfer) {
            return new Response(transfer.id(), statusCode(transfer.status()), transfer.sourceAccount(),
                    transfer.destinationAccount(), transfer.amount(), transfer.createdAt());
        }
    }

    static String statusCode(TransferStatus status) {
        return switch (status) {
            case APPLIED -> "APLICADA";
            case REJECTED -> "RECHAZADA";
        };
    }
}
