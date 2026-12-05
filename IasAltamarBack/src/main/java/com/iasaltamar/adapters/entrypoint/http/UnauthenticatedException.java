package com.iasaltamar.adapters.entrypoint.http;

public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException() {
        super("Missing or invalid X-Cliente-Id header");
    }
}
