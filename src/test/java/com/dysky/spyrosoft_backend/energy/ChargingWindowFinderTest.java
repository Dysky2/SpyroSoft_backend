package com.dysky.spyrosoft_backend.energy;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ChargingWindowFinderTest {

    private final ChargingWindowFinder finder = new ChargingWindowFinder();

    @Test
    void findsWindowWithHighestAverageCleanEnergy() {
        List<GenerationInterval> intervals = timeline("2026-12-10T10:00:00Z", 10, 20, 80, 90, 30, 10);

        ChargingWindow window = finder.findBest(intervals, 1).orElseThrow();

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T11:00:00Z"));
        assertThat(window.end()).isEqualTo(Instant.parse("2026-12-10T12:00:00Z"));
        assertThat(window.cleanEnergyPercent()).isEqualTo(85.0);
    }

    @Test
    void sumsOnlyCleanFuels() {
        List<GenerationInterval> intervals = List.of(
                interval("2026-12-10T10:00:00Z", Map.of("wind", 30.0, "solar", 10.0, "gas", 60.0)),
                interval("2026-12-10T10:30:00Z", Map.of("nuclear", 20.0, "biomass", 5.0, "hydro", 5.0, "coal", 70.0)));

        ChargingWindow window = finder.findBest(intervals, 1).orElseThrow();

        assertThat(window.cleanEnergyPercent()).isEqualTo(35.0);
    }

    @Test
    void windowCanCrossMidnight() {
        List<GenerationInterval> intervals = timeline("2026-12-10T23:00:00Z", 10, 70, 90, 10);

        ChargingWindow window = finder.findBest(intervals, 1).orElseThrow();

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T23:30:00Z"));
        assertThat(window.end()).isEqualTo(Instant.parse("2026-12-11T00:30:00Z"));
    }

    @Test
    void onTieTheEarliestWindowWins() {
        List<GenerationInterval> intervals = timeline("2026-12-10T10:00:00Z", 50, 50, 50, 50);

        ChargingWindow window = finder.findBest(intervals, 1).orElseThrow();

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T10:00:00Z"));
    }

    @Test
    void windowDoesNotSpanGapInData() {
        List<GenerationInterval> intervals = new ArrayList<>(timeline("2026-12-10T10:00:00Z", 10, 90));
        intervals.addAll(timeline("2026-12-10T12:00:00Z", 90, 20));

        ChargingWindow window = finder.findBest(intervals, 1).orElseThrow();

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T12:00:00Z"));
        assertThat(window.cleanEnergyPercent()).isEqualTo(55.0);
    }

    @Test
    void returnsEmptyWhenNotEnoughIntervals() {
        List<GenerationInterval> intervals = timeline("2026-12-10T10:00:00Z", 50, 50, 50);

        Optional<ChargingWindow> window = finder.findBest(intervals, 2);

        assertThat(window).isEmpty();
    }

    @Test
    void sixHourWindowUsesTwelveIntervals() {
        List<GenerationInterval> intervals = timeline("2026-12-10T00:00:00Z",
                10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 70);

        ChargingWindow window = finder.findBest(intervals, 6).orElseThrow();

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T00:30:00Z"));
        assertThat(window.end()).isEqualTo(Instant.parse("2026-12-10T06:30:00Z"));
        assertThat(window.cleanEnergyPercent()).isEqualTo(15.0);
    }

    private List<GenerationInterval> timeline(String firstStart, double... windShares) {
        List<GenerationInterval> intervals = new ArrayList<>();
        Instant start = Instant.parse(firstStart);
        for (double share : windShares) {
            intervals.add(new GenerationInterval(start, start.plusSeconds(30 * 60), Map.of("wind", share)));
            start = start.plusSeconds(30 * 60);
        }
        return intervals;
    }

    private GenerationInterval interval(String from, Map<String, Double> mix) {
        Instant start = Instant.parse(from);
        return new GenerationInterval(start, start.plusSeconds(30 * 60), mix);
    }
}
