package com.iasaltamar.core.domain.constants;

import java.time.ZoneOffset;

/**
 * Business limits of immediate transfers between Altamar accounts (assignment, sections 4.2 and 4.3).
 */
public final class TransferConstants {

    public static final long MIN_AMOUNT = 1_000L;
    public static final long MAX_AMOUNT = 3_000_000L;
    public static final long DAILY_LIMIT = 5_000_000L;

    /** The daily limit uses the Colombian calendar day: UTC-5, no daylight saving time. */
    public static final ZoneOffset OPERATING_OFFSET = ZoneOffset.ofHours(-5);

    public static final String ACCOUNT_NUMBER_PATTERN = "\\d{10}";
    public static final int DESCRIPTION_MAX_LENGTH = 60;

    private TransferConstants() {
    }
}
