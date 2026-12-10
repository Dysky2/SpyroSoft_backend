package com.dysky.spyrosoft_backend.energy;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EnergyMixCalculatorTest {

    private final EnergyMixCalculator calculator = new EnergyMixCalculator();
    private final DayRange day = DayRange.of(LocalDate.of(2026, 12, 10));

    @Test
    void averagesEachFuelAndSumsCleanFuels() {
        List<GenerationInterval> intervals = List.of(
                interval("2026-12-10T10:00:00Z", Map.of("wind", 40.0, "nuclear", 10.0, "gas", 50.0)),
                interval("2026-12-10T10:30:00Z", Map.of("wind", 60.0, "nuclear", 10.0, "gas", 30.0)));

        DailyEnergyMix mix = calculator.averageForDay(day, intervals);

        assertThat(mix.sources()).containsEntry("wind", 50.0).containsEntry("nuclear", 10.0).containsEntry("gas", 40.0);
        assertThat(mix.cleanEnergyPercent()).isEqualTo(60.0);
        assertThat(mix.intervalCount()).isEqualTo(2);
    }

    @Test
    void ignoresIntervalsOutsideTheDay() {
        List<GenerationInterval> intervals = List.of(
                interval("2026-12-09T23:30:00Z", Map.of("wind", 100.0)),
                interval("2026-12-10T00:00:00Z", Map.of("wind", 20.0)),
                interval("2026-12-11T00:00:00Z", Map.of("wind", 100.0)));

        DailyEnergyMix mix = calculator.averageForDay(day, intervals);

        assertThat(mix.intervalCount()).isEqualTo(1);
        assertThat(mix.sources()).containsEntry("wind", 20.0);
    }

    @Test
    void partialDayIsAveragedOverAvailableIntervalsOnly() {
        List<GenerationInterval> intervals = List.of(
                interval("2026-12-10T00:00:00Z", Map.of("solar", 30.0)),
                interval("2026-12-10T00:30:00Z", Map.of("solar", 30.0)),
                interval("2026-12-10T01:00:00Z", Map.of("solar", 30.0)));

        DailyEnergyMix mix = calculator.averageForDay(day, intervals);

        assertThat(mix.cleanEnergyPercent()).isEqualTo(30.0);
        assertThat(mix.intervalCount()).isEqualTo(3);
    }

    @Test
    void dayWithoutDataHasNullCleanEnergyAndNoSources() {
        DailyEnergyMix mix = calculator.averageForDay(day, List.of());

        assertThat(mix.cleanEnergyPercent()).isNull();
        assertThat(mix.sources()).isEmpty();
        assertThat(mix.intervalCount()).isZero();
    }

    @Test
    void roundsToOneDecimalPlace() {
        List<GenerationInterval> intervals = List.of(
                interval("2026-12-10T10:00:00Z", Map.of("wind", 10.0)),
                interval("2026-12-10T10:30:00Z", Map.of("wind", 10.0)),
                interval("2026-12-10T11:00:00Z", Map.of("wind", 10.1)));

        DailyEnergyMix mix = calculator.averageForDay(day, intervals);

        assertThat(mix.sources()).containsEntry("wind", 10.0);
        assertThat(mix.cleanEnergyPercent()).isEqualTo(10.0);
    }

    private GenerationInterval interval(String from, Map<String, Double> mix) {
        Instant start = Instant.parse(from);
        return new GenerationInterval(start, start.plusSeconds(30 * 60), mix);
    }
}
