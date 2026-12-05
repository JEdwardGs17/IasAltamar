package com.iasaltamar.config;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.pattern.CompositeConverter;

import java.util.regex.Pattern;

/**
 * Masks every 10-digit sequence in log output (XXXXXX3307), wherever it comes from: request paths,
 * query strings or exception messages. Full account numbers never reach the logs.
 */
public class AccountNumberMaskingConverter extends CompositeConverter<ILoggingEvent> {

    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("(?<!\\d)\\d{6}(\\d{4})(?!\\d)");

    @Override
    protected String transform(ILoggingEvent event, String in) {
        return ACCOUNT_NUMBER.matcher(in).replaceAll("XXXXXX$1");
    }
}
