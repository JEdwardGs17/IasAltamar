package com.iasaltamar.core.domain.errors;

public class BusinessException extends RuntimeException {

    private final BusinessError error;

    public BusinessException(BusinessError error) {
        super(error.name());
        this.error = error;
    }

    public BusinessError getError() {
        return error;
    }
}
