package com.dysky.spyrosoft_backend.energy;

import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CarbonIntensityClientTest {

    private static final String BASE_URL = "https://api.example.test";

    private MockRestServiceServer server;
    private CarbonIntensityClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new CarbonIntensityClient(builder.build());
    }

    @Test
    void mapsIntervalsByFuelNameAndSkipsIntervalBeforeFrom() {
        String json = """
                {"data": [
                  {"from": "2026-12-10T11:30Z", "to": "2026-12-10T12:00Z",
                   "generationmix": [{"fuel": "wind", "perc": 10.0}]},
                  {"from": "2026-12-10T12:00Z", "to": "2026-12-10T12:30Z",
                   "generationmix": [{"fuel": "wind", "perc": 55.4}, {"fuel": "gas", "perc": 25.7}]}
                ]}
                """;
        server.expect(requestTo(BASE_URL + "/generation/2026-12-10T12:00Z/2026-12-10T12:30Z"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<GenerationInterval> intervals = client.getGeneration(
                Instant.parse("2026-12-10T12:00:00Z"), Instant.parse("2026-12-10T12:30:00Z"));

        assertThat(intervals).hasSize(1);
        GenerationInterval interval = intervals.getFirst();
        assertThat(interval.from()).isEqualTo(Instant.parse("2026-12-10T12:00:00Z"));
        assertThat(interval.to()).isEqualTo(Instant.parse("2026-12-10T12:30:00Z"));
        assertThat(interval.mix()).containsEntry("wind", 55.4).containsEntry("gas", 25.7);
        server.verify();
    }

    @Test
    void throwsEnergyDataUnavailableWhenApiFails() {
        server.expect(requestTo(BASE_URL + "/generation/2026-12-10T12:00Z/2026-12-10T12:30Z"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.getGeneration(
                Instant.parse("2026-12-10T12:00:00Z"), Instant.parse("2026-12-10T12:30:00Z")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(ErrorCode.ENERGY_DATA_UNAVAILABLE);
    }

    @Test
    void returnsLastSuccessfulResponseWhenApiFailsForCoveredRange() {
        String json = """
                {"data": [
                  {"from": "2026-12-10T12:00Z", "to": "2026-12-10T12:30Z",
                   "generationmix": [{"fuel": "wind", "perc": 40.0}]},
                  {"from": "2026-12-10T12:30Z", "to": "2026-12-10T13:00Z",
                   "generationmix": [{"fuel": "wind", "perc": 60.0}]}
                ]}
                """;
        server.expect(requestTo(BASE_URL + "/generation/2026-12-10T12:00Z/2026-12-10T13:00Z"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/generation/2026-12-10T12:30Z/2026-12-10T13:00Z"))
                .andRespond(withServerError());

        client.getGeneration(Instant.parse("2026-12-10T12:00:00Z"), Instant.parse("2026-12-10T13:00:00Z"));
        List<GenerationInterval> intervals = client.getGeneration(
                Instant.parse("2026-12-10T12:30:00Z"), Instant.parse("2026-12-10T13:00:00Z"));

        assertThat(intervals).hasSize(1);
        assertThat(intervals.getFirst().mix()).containsEntry("wind", 60.0);
        server.verify();
    }

    @Test
    void stillFailsWhenLastResponseDoesNotCoverRange() {
        String json = """
                {"data": [
                  {"from": "2026-12-10T12:00Z", "to": "2026-12-10T12:30Z",
                   "generationmix": [{"fuel": "wind", "perc": 40.0}]}
                ]}
                """;
        server.expect(requestTo(BASE_URL + "/generation/2026-12-10T12:00Z/2026-12-10T12:30Z"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/generation/2026-12-11T00:00Z/2026-12-11T00:30Z"))
                .andRespond(withServerError());

        client.getGeneration(Instant.parse("2026-12-10T12:00:00Z"), Instant.parse("2026-12-10T12:30:00Z"));

        assertThatThrownBy(() -> client.getGeneration(
                Instant.parse("2026-12-11T00:00:00Z"), Instant.parse("2026-12-11T00:30:00Z")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(ErrorCode.ENERGY_DATA_UNAVAILABLE);
    }
}
