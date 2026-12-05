package com.iasaltamar.core.domain.model;

import com.iasaltamar.core.domain.constants.TransferConstants;

import java.time.Duration;
import java.time.Instant;

/**
 * Colombian calendar day expressed as a UTC range [start, end), used for the daily limit.
 */
public record OperatingDay(Instant start, Instant end) {

    public static OperatingDay containing(Instant instant) {
        Instant start = instant.atOffset(TransferConstants.OPERATING_OFFSET)
                .toLocalDate()
                .atStartOfDay()
                .toInstant(TransferConstants.OPERATING_OFFSET);
        return new OperatingDay(start, start.plus(Duration.ofDays(1)));
    }
}
