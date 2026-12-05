package com.iasaltamar.adapters.entrypoint.http;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Error format of the contract: {"codigo":"...","mensaje":"...","campos":[{"campo":"...","mensaje":"..."}]}.
 */
public record ErrorResponse(
        @JsonProperty("codigo") String code,
        @JsonProperty("mensaje") String message,
        @JsonProperty("campos") List<FieldError> fields
) {

    public record FieldError(
            @JsonProperty("campo") String field,
            @JsonProperty("mensaje") String message
    ) {
    }
}
