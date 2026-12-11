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
        Instant now = clock.instant();
        List<GenerationInterval> intervals = getThreeDays(now);

        List<DailyEnergyMix> result = new ArrayList<>();
        for (DayRange day : DayRange.nextThreeDays(now)) {
            result.add(mixCalculator.averageForDay(day, intervals));
        }
        return result;
    }

    /**
     * Both features ask the API for the same range (today, tomorrow and the day after in London),
     * which always contains the next 48 hours. Thanks to that the client's fallback response
     * from one feature also covers the other.
     */
    private List<GenerationInterval> getThreeDays(Instant now) {
        List<DayRange> days = DayRange.nextThreeDays(now);
        return carbonIntensityClient.getGeneration(days.getFirst().start(), days.getLast().end());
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

        List<GenerationInterval> intervals = new ArrayList<>();
        for (GenerationInterval interval : getThreeDays(now)) {
            if (!interval.from().isBefore(searchStart) && interval.from().isBefore(searchEnd)) {
                intervals.add(interval);
            }
        }
        return windowFinder.findBest(intervals, hours)
                .orElseThrow(() -> new ApiException(ErrorCode.ENERGY_DATA_UNAVAILABLE,
                        "Not enough forecast data to find a charging window."));
    }
}
