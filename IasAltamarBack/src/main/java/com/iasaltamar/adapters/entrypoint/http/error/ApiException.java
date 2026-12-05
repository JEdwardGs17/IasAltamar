package com.iasaltamar.adapters.entrypoint.http.error;

import java.util.List;

/**
 * Error detected at the HTTP edge (authentication, request format), before reaching the core.
 */
public class ApiException extends RuntimeException {

    private final ApiError error;
    private final transient List<ErrorResponse.InvalidField> fields;

    public ApiException(ApiError error) {
        this(error, List.of());
    }

    public ApiException(ApiError error, List<ErrorResponse.InvalidField> fields) {
        super(error.name());
        this.error = error;
        this.fields = List.copyOf(fields);
    }

    public ApiError getError() {
        return error;
    }

    public List<ErrorResponse.InvalidField> getFields() {
        return fields;
    }
}
