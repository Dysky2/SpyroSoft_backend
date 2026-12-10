package com.dysky.spyrosoft_backend.energy;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DayRangeTest {

    @Test
    void winterDayIsTheSameAsUtcDay() {
        DayRange day = DayRange.of(LocalDate.of(2026, 12, 10));

        assertThat(day.start()).isEqualTo(Instant.parse("2026-12-10T00:00:00Z"));
        assertThat(day.end()).isEqualTo(Instant.parse("2026-12-11T00:00:00Z"));
    }

    @Test
    void summerDayStartsOneHourEarlierInUtc() {
        DayRange day = DayRange.of(LocalDate.of(2026, 7, 10));

        assertThat(day.start()).isEqualTo(Instant.parse("2026-07-09T23:00:00Z"));
        assertThat(day.end()).isEqualTo(Instant.parse("2026-07-10T23:00:00Z"));
    }

    @Test
    void springClockChangeDayHas23Hours() {
        DayRange day = DayRange.of(LocalDate.of(2027, 3, 28));

        assertThat(Duration.between(day.start(), day.end())).isEqualTo(Duration.ofHours(23));
    }

    @Test
    void autumnClockChangeDayHas25Hours() {
        DayRange day = DayRange.of(LocalDate.of(2026, 10, 25));

        assertThat(Duration.between(day.start(), day.end())).isEqualTo(Duration.ofHours(25));
    }

    @Test
    void nextThreeDaysUsesLondonDateNotUtcDate() {
        Instant now = Instant.parse("2026-07-10T23:30:00Z");

        List<DayRange> days = DayRange.nextThreeDays(now);

        assertThat(days).extracting(DayRange::date).containsExactly(
                LocalDate.of(2026, 7, 11), LocalDate.of(2026, 7, 12), LocalDate.of(2026, 7, 13));
    }
}
