package com.dysky.spyrosoft_backend.energy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * One calendar day in Great Britain as a UTC range [start, end).
 * Day boundaries are counted in Europe/London, so on clock change days a day lasts
 * 23 or 25 hours (46 or 50 half-hour intervals) instead of 24.
 */
public record DayRange(LocalDate date, Instant start, Instant end) {

    public static final ZoneId UK_ZONE = ZoneId.of("Europe/London");

    public static DayRange of(LocalDate date) {
        Instant start = date.atStartOfDay(UK_ZONE).toInstant();
        Instant end = date.plusDays(1).atStartOfDay(UK_ZONE).toInstant();
        return new DayRange(date, start, end);
    }

    /**
     * Today, tomorrow and the day after tomorrow, where "today" is the current date in London.
     */
    public static List<DayRange> nextThreeDays(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, UK_ZONE);
        return List.of(of(today), of(today.plusDays(1)), of(today.plusDays(2)));
    }
}
