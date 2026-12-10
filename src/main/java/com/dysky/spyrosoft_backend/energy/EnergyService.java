package com.dysky.spyrosoft_backend.energy;

import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class EnergyService {

    private static final Duration SEARCH_RANGE = Duration.ofHours(48);

    private final CarbonIntensityClient carbonIntensityClient;
    private final Clock clock;
    private final EnergyMixCalculator mixCalculator = new EnergyMixCalculator();
    private final ChargingWindowFinder windowFinder = new ChargingWindowFinder();

    public EnergyService(CarbonIntensityClient carbonIntensityClient, Clock clock) {
        this.carbonIntensityClient = carbonIntensityClient;
        this.clock = clock;
    }

    public List<DailyEnergyMix> getMixForThreeDays() {
        List<DayRange> days = DayRange.nextThreeDays(clock.instant());
        List<GenerationInterval> intervals =
                carbonIntensityClient.getGeneration(days.getFirst().start(), days.getLast().end());

        List<DailyEnergyMix> result = new ArrayList<>();
        for (DayRange day : days) {
            result.add(mixCalculator.averageForDay(day, intervals));
        }
        return result;
    }

    /**
     * Searches from {@code from} (or from now, when it is missing or in the past)
     * up to now + 48 hours, which is how far the forecast reaches.
     */
    public ChargingWindow findBestChargingWindow(int hours, Instant from) {
        if (hours < 1 || hours > 6) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Charging time must be between 1 and 6 hours.");
        }

        Instant now = clock.instant();
        Instant searchEnd = now.plus(SEARCH_RANGE);
        Instant searchStart = (from == null || from.isBefore(now)) ? now : from;

        if (searchStart.plus(Duration.ofHours(hours)).isAfter(searchEnd)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "The charging window must fit within the next 48 hours.");
        }

        List<GenerationInterval> intervals = carbonIntensityClient.getGeneration(searchStart, searchEnd);
        return windowFinder.findBest(intervals, hours)
                .orElseThrow(() -> new ApiException(ErrorCode.ENERGY_DATA_UNAVAILABLE,
                        "Not enough forecast data to find a charging window."));
    }
}
