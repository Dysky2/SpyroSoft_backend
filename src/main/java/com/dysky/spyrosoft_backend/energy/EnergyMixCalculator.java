package com.dysky.spyrosoft_backend.energy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class EnergyMixCalculator {

    public static final Set<String> CLEAN_FUELS = Set.of("biomass", "nuclear", "hydro", "wind", "solar");

    /**
     * Averages every fuel over the intervals that start within the given day.
     * The average is taken over the intervals that exist, not over a full day of 48,
     * so a partially forecast day is not underestimated. Values are rounded only at the end.
     */
    public DailyEnergyMix averageForDay(DayRange day, List<GenerationInterval> intervals) {
        Map<String, Double> sums = new TreeMap<>();
        int count = 0;

        for (GenerationInterval interval : intervals) {
            boolean inDay = !interval.from().isBefore(day.start()) && interval.from().isBefore(day.end());
            if (!inDay) {
                continue;
            }
            count++;
            for (Map.Entry<String, Double> entry : interval.mix().entrySet()) {
                sums.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }

        if (count == 0) {
            return new DailyEnergyMix(day.date(), null, Map.of(), 0);
        }

        Map<String, Double> sources = new TreeMap<>();
        double cleanEnergy = 0;
        for (Map.Entry<String, Double> entry : sums.entrySet()) {
            double average = entry.getValue() / count;
            sources.put(entry.getKey(), round(average));
            if (CLEAN_FUELS.contains(entry.getKey())) {
                cleanEnergy += average;
            }
        }

        return new DailyEnergyMix(day.date(), round(cleanEnergy), sources, count);
    }

    private double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
