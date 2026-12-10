package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.TestcontainersConfiguration;
import com.dysky.spyrosoft_backend.charger.Charger;
import com.dysky.spyrosoft_backend.charger.ChargerRepository;
import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against a real PostgreSQL with all Flyway migrations, so the overlap query
 * and the exclusion constraint are checked exactly as they work in production.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, ReservationIntegrationTest.FixedClockConfig.class})
class ReservationIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private ChargerRepository chargerRepository;

    private final UUID client = UUID.randomUUID();

    @BeforeEach
    void cleanReservations() {
        reservationRepository.deleteAll();
    }

    @Test
    void seedMigrationCreatesFiveChargers() {
        assertThat(chargerRepository.count()).isEqualTo(5);
    }

    @Test
    void adjacentSlotsOnTheSameChargerDoNotConflict() {
        reservationService.create(client, request(1L, "2026-12-11T10:00:00Z", 2));

        ReservationResponse second = reservationService.create(client, request(1L, "2026-12-11T12:00:00Z", 2));

        assertThat(second.startTime()).isEqualTo(Instant.parse("2026-12-11T12:00:00Z"));
    }

    @Test
    void differentChargersCanBeBookedAtTheSameTime() {
        reservationService.create(client, request(1L, "2026-12-11T10:00:00Z", 2));

        ReservationResponse other = reservationService.create(client, request(2L, "2026-12-11T10:00:00Z", 2));

        assertThat(other.chargerId()).isEqualTo(2L);
    }

    @Test
    void overlappingSlotOnTheSameChargerIsRejected() {
        reservationService.create(client, request(1L, "2026-12-11T10:00:00Z", 2));

        assertThatThrownBy(() -> reservationService.create(client, request(1L, "2026-12-11T11:30:00Z", 1)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(ErrorCode.RESERVATION_CONFLICT);
    }

    @Test
    void cancelledReservationFreesTheSlot() {
        ReservationResponse first = reservationService.create(client, request(1L, "2026-12-11T10:00:00Z", 2));
        reservationService.cancel(client, first.id());

        ReservationResponse again = reservationService.create(client, request(1L, "2026-12-11T10:00:00Z", 2));

        assertThat(again.status()).isEqualTo(ReservationStatus.ACTIVE);
    }

    @Test
    void databaseConstraintRejectsOverlapEvenWithoutServiceCheck() {
        Charger charger = chargerRepository.findById(1L).orElseThrow();
        reservationRepository.saveAndFlush(new Reservation(charger, client.toString(),
                Instant.parse("2026-12-11T10:00:00Z"), Instant.parse("2026-12-11T12:00:00Z"), NOW));

        Reservation overlapping = new Reservation(charger, client.toString(),
                Instant.parse("2026-12-11T11:00:00Z"), Instant.parse("2026-12-11T13:00:00Z"), NOW);

        assertThatThrownBy(() -> reservationRepository.saveAndFlush(overlapping))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(NestedExceptionUtils.getMostSpecificCause(ex).getMessage())
                        .contains("ex_reservation_no_overlap"));
    }

    private CreateReservationRequest request(Long chargerId, String start, int hours) {
        return new CreateReservationRequest(chargerId, Instant.parse(start), hours);
    }
}
