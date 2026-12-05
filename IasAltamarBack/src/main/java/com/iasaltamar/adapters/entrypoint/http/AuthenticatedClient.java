package com.iasaltamar.adapters.entrypoint.http;

/**
 * Client identified by the X-Cliente-Id header (simulated session). Declaring it as a controller
 * parameter makes authentication mandatory for that endpoint.
 */
public record AuthenticatedClient(String id) {
}
