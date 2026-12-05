package com.iasaltamar.adapters.entrypoint.http;

import java.util.List;

/**
 * The request has format errors. Carries every invalid field, not only the first one.
 */
public class InvalidRequestException extends RuntimeException {

    private final transient List<ErrorResponse.FieldError> fields;

    public InvalidRequestException(List<ErrorResponse.FieldError> fields) {
        super("Invalid request fields: " + fields.stream().map(ErrorResponse.FieldError::field).toList());
        this.fields = List.copyOf(fields);
    }

    public List<ErrorResponse.FieldError> getFields() {
        return fields;
    }
}
