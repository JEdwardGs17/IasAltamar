package com.iasaltamar.core.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class OperatingDayTest {

    @Test
    void usesTheColombianCalendarDay() {
        // T-0003 was created on 2026-12-02 in UTC, but on December 1 in Colombia (20:30).
        OperatingDay day = OperatingDay.containing(Instant.parse("2026-12-02T01:30:00Z"));

        assertThat(day.start()).isEqualTo(Instant.parse("2026-12-01T05:00:00Z"));
        assertThat(day.end()).isEqualTo(Instant.parse("2026-12-02T05:00:00Z"));
    }

    @Test
    void midnightInColombiaStartsANewDay() {
        OperatingDay beforeMidnight = OperatingDay.containing(Instant.parse("2026-12-02T04:59:59Z"));
        OperatingDay atMidnight = OperatingDay.containing(Instant.parse("2026-12-02T05:00:00Z"));

        assertThat(beforeMidnight.end()).isEqualTo(atMidnight.start());
    }
}
