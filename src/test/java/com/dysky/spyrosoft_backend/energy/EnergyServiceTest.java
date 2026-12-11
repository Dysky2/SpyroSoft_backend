package com.dysky.spyrosoft_backend.energy;

import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnergyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:38:00Z");

    private final CarbonIntensityClient client = mock(CarbonIntensityClient.class);
    private final EnergyService service = new EnergyService(client, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void mixAsksForTodayTomorrowAndDayAfterInOneCall() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-12-10T12:00:00Z", 40.0),
                interval("2026-12-11T12:00:00Z", 60.0)));

        List<DailyEnergyMix> mix = service.getMixForThreeDays();

        verify(client).getGeneration(Instant.parse("2026-12-10T00:00:00Z"), Instant.parse("2026-12-13T00:00:00Z"));
        assertThat(mix).extracting(DailyEnergyMix::date).containsExactly(
                LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 12));
        assertThat(mix).extracting(DailyEnergyMix::cleanEnergyPercent).containsExactly(40.0, 60.0, null);
    }

    @Test
    void windowAsksForTheSameThreeDaysAsMix() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-12-10T11:00:00Z", 50.0), interval("2026-12-10T11:30:00Z", 50.0)));

        ChargingWindow window = service.findBestChargingWindow(1, null);

        verify(client).getGeneration(Instant.parse("2026-12-10T00:00:00Z"), Instant.parse("2026-12-13T00:00:00Z"));
        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T11:00:00Z"));
    }

    @Test
    void windowIgnoresIntervalsBeforeNowAndAfter48Hours() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-12-10T10:00:00Z", 100.0), interval("2026-12-10T10:30:00Z", 100.0),
                interval("2026-12-10T11:00:00Z", 20.0), interval("2026-12-10T11:30:00Z", 20.0),
                interval("2026-12-12T10:30:00Z", 100.0), interval("2026-12-12T11:00:00Z", 100.0)));

        ChargingWindow window = service.findBestChargingWindow(1, null);

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T11:00:00Z"));
        assertThat(window.cleanEnergyPercent()).isEqualTo(20.0);
    }

    @Test
    void fromInThePastIsReplacedWithNow() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-12-10T09:00:00Z", 100.0), interval("2026-12-10T09:30:00Z", 100.0),
                interval("2026-12-10T11:00:00Z", 50.0), interval("2026-12-10T11:30:00Z", 50.0)));

        ChargingWindow window = service.findBestChargingWindow(1, Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(window.start()).isEqualTo(Instant.parse("2026-12-10T11:00:00Z"));
    }

    @Test
    void rejectsHoursOutsideOneToSix() {
        assertThatThrownBy(() -> service.findBestChargingWindow(7, null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> service.findBestChargingWindow(0, null))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsFromThatLeavesNoRoomWithin48Hours() {
        assertThatThrownBy(() -> service.findBestChargingWindow(3, Instant.parse("2026-12-12T09:00:00Z")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void notEnoughForecastDataGivesEnergyDataUnavailable() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(interval("2026-12-10T11:00:00Z", 50.0)));

        assertThatThrownBy(() -> service.findBestChargingWindow(1, null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(ErrorCode.ENERGY_DATA_UNAVAILABLE);
    }

    private GenerationInterval interval(String from, double wind) {
        Instant start = Instant.parse(from);
        return new GenerationInterval(start, start.plusSeconds(30 * 60), Map.of("wind", wind, "gas", 100 - wind));
    }
}
