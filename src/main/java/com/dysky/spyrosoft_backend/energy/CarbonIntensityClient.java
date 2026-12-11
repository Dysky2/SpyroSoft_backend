package com.dysky.spyrosoft_backend.energy;

import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class CarbonIntensityClient {

    private static final DateTimeFormatter API_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm'Z'").withZone(ZoneOffset.UTC);

    private final RestClient restClient;

    /**
     * Last successful response, used only when the API fails. Normal requests always go
     * to the API, because the forecast can change at any time.
     */
    private volatile LastResponse lastResponse;

    public CarbonIntensityClient(RestClient carbonIntensityRestClient) {
        this.restClient = carbonIntensityRestClient;
    }

    /**
     * Returns half-hour intervals that start at or after {@code from} and before {@code to}.
     * When the API fails, the last successful response is returned instead if it covers this range.
     */
    public List<GenerationInterval> getGeneration(Instant from, Instant to) {
        try {
            List<GenerationInterval> intervals = fetchGeneration(from, to);
            lastResponse = new LastResponse(from, to, List.copyOf(intervals));
            return intervals;
        } catch (ApiException ex) {
            LastResponse last = lastResponse;
            if (last == null || last.from().isAfter(from) || last.to().isBefore(to)) {
                throw ex;
            }
            log.warn("Carbon Intensity API unavailable, returning the last successful response");
            List<GenerationInterval> intervals = new ArrayList<>();
            for (GenerationInterval interval : last.intervals()) {
                if (!interval.from().isBefore(from) && interval.from().isBefore(to)) {
                    intervals.add(interval);
                }
            }
            return intervals;
        }
    }

    /**
     * The API also returns the interval ending exactly at {@code from}, so it is skipped.
     * The path is built as a plain string because URI variables would encode ':' as %3A,
     * which the API rejects with 400.
     */
    private List<GenerationInterval> fetchGeneration(Instant from, Instant to) {
        String path = "/generation/" + API_TIME_FORMAT.format(from) + "/" + API_TIME_FORMAT.format(to);
        GenerationResponse response;
        try {
            response = restClient.get()
                    .uri(path)
                    .retrieve()
                    .body(GenerationResponse.class);
        } catch (RestClientException ex) {
            log.warn("Carbon Intensity API request failed", ex);
            throw unavailable();
        }

        if (response == null || response.data() == null) {
            throw unavailable();
        }

        List<GenerationInterval> intervals = new ArrayList<>();
        for (GenerationData data : response.data()) {
            Instant start = data.from().toInstant();
            if (start.isBefore(from)) {
                continue;
            }
            Map<String, Double> mix = new HashMap<>();
            for (FuelShare share : data.generationmix()) {
                mix.put(share.fuel(), share.perc());
            }
            intervals.add(new GenerationInterval(start, data.to().toInstant(), mix));
        }
        return intervals;
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.ENERGY_DATA_UNAVAILABLE,
                "Energy data is currently unavailable. Please try again later.");
    }

    private record LastResponse(Instant from, Instant to, List<GenerationInterval> intervals) {
    }

    record GenerationResponse(List<GenerationData> data) {
    }

    record GenerationData(OffsetDateTime from, OffsetDateTime to, List<FuelShare> generationmix) {
    }

    record FuelShare(String fuel, double perc) {
    }
}
