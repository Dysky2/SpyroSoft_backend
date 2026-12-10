package com.dysky.spyrosoft_backend.energy;

import java.time.LocalDate;
import java.util.Map;

/**
 * Average energy mix of one day. {@code intervalCount} tells how many half-hour intervals
 * the averages are based on: the forecast usually ends during the day after tomorrow,
 * so that day is only partially covered. With no data {@code cleanEnergyPercent} is null.
 */
public record DailyEnergyMix(LocalDate date, Double cleanEnergyPercent, Map<String, Double> sources,
                             int intervalCount) {
}
