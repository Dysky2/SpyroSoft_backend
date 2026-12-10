package com.dysky.spyrosoft_backend.energy;

import java.util.List;
import java.util.Optional;

public class ChargingWindowFinder {

    /**
     * Finds the window of {@code hours * 2} consecutive half-hour intervals with the highest
     * average share of clean energy. Intervals must be sorted by start time.
     * <ul>
     *   <li>A window may cross midnight: intervals are treated as one continuous timeline.</li>
     *   <li>A window must not span a gap in the data, otherwise its average would describe
     *       a period we know nothing about.</li>
     *   <li>On a tie the earliest window wins, so the driver can charge sooner.</li>
     * </ul>
     * Returns empty when there are not enough consecutive intervals.
     */
    public Optional<ChargingWindow> findBest(List<GenerationInterval> intervals, int hours) {
        int size = hours * 2;
        ChargingWindow best = null;

        for (int first = 0; first + size <= intervals.size(); first++) {
            int last = first + size - 1;
            if (!isContinuous(intervals, first, last)) {
                continue;
            }

            double sum = 0;
            for (int i = first; i <= last; i++) {
                sum += cleanEnergy(intervals.get(i));
            }
            double average = sum / size;

            if (best == null || average > best.cleanEnergyPercent()) {
                best = new ChargingWindow(intervals.get(first).from(), intervals.get(last).to(), average);
            }
        }

        if (best == null) {
            return Optional.empty();
        }
        return Optional.of(new ChargingWindow(best.start(), best.end(), round(best.cleanEnergyPercent())));
    }

    private boolean isContinuous(List<GenerationInterval> intervals, int first, int last) {
        for (int i = first; i < last; i++) {
            if (!intervals.get(i).to().equals(intervals.get(i + 1).from())) {
                return false;
            }
        }
        return true;
    }

    private double cleanEnergy(GenerationInterval interval) {
        double clean = 0;
        for (String fuel : EnergyMixCalculator.CLEAN_FUELS) {
            clean += interval.mix().getOrDefault(fuel, 0.0);
        }
        return clean;
    }

    private double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
