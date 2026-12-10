package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.charger.Charger;
import com.dysky.spyrosoft_backend.charger.ChargerRepository;
import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:38:00Z");
    private static final UUID CLIENT_ID = UUID.fromString("3f2b8c1e-6a4d-4c4e-9a51-2d7f0e8b9c10");

    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final ChargerRepository chargerRepository = mock(ChargerRepository.class);
    private final ReservationService service =
            new ReservationService(reservationRepository, chargerRepository, Clock.fixed(NOW, ZoneOffset.UTC));

    private final Charger charger = mock(Charger.class);

    @BeforeEach
    void setUp() {
        when(charger.getId()).thenReturn(1L);
        when(chargerRepository.findById(1L)).thenReturn(Optional.of(charger));
        when(reservationRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsActiveReservationWithEndCalculatedFromDuration() {
        ReservationResponse response = service.create(CLIENT_ID, request("2026-12-10T11:30:00Z", 2));

        assertThat(response.chargerId()).isEqualTo(1L);
        assertThat(response.startTime()).isEqualTo(Instant.parse("2026-12-10T11:30:00Z"));
        assertThat(response.endTime()).isEqualTo(Instant.parse("2026-12-10T13:30:00Z"));
        assertThat(response.status()).isEqualTo(ReservationStatus.ACTIVE);
        assertThat(response.createdAt()).isEqualTo(NOW);
    }

    @Test
    void checksOverlapWithTheNewSlot() {
        service.create(CLIENT_ID, request("2026-12-10T11:30:00Z", 2));

        verify(reservationRepository).existsOverlapping(1L, ReservationStatus.ACTIVE,
                Instant.parse("2026-12-10T11:30:00Z"), Instant.parse("2026-12-10T13:30:00Z"));
    }

    @Test
    void rejectsStartInThePast() {
        assertError(() -> service.create(CLIENT_ID, request("2026-12-10T10:30:00Z", 1)),
                ErrorCode.RESERVATION_IN_PAST);
    }

    @Test
    void rejectsStartThatIsNotOnTheHourOrHalfPast() {
        assertError(() -> service.create(CLIENT_ID, request("2026-12-10T11:15:00Z", 1)),
                ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void rejectsUnknownCharger() {
        when(chargerRepository.findById(99L)).thenReturn(Optional.empty());

        assertError(() -> service.create(CLIENT_ID,
                        new CreateReservationRequest(99L, Instant.parse("2026-12-10T11:30:00Z"), 1)),
                ErrorCode.CHARGER_NOT_FOUND);
    }

    @Test
    void rejectsOverlappingSlotAndDoesNotSave() {
        when(reservationRepository.existsOverlapping(any(), any(), any(), any())).thenReturn(true);

        assertError(() -> service.create(CLIENT_ID, request("2026-12-10T11:30:00Z", 2)),
                ErrorCode.RESERVATION_CONFLICT);
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void concurrentBookingRejectedByDatabaseGivesConflict() {
        when(reservationRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException(
                "could not execute statement",
                new RuntimeException("ERROR: conflicting key value violates exclusion constraint \"ex_reservation_no_overlap\"")));

        assertError(() -> service.create(CLIENT_ID, request("2026-12-10T11:30:00Z", 2)),
                ErrorCode.RESERVATION_CONFLICT);
    }

    @Test
    void otherDatabaseErrorsAreNotHidden() {
        DataIntegrityViolationException other = new DataIntegrityViolationException(
                "could not execute statement", new RuntimeException("violates check constraint \"ck_reservation_duration\""));
        when(reservationRepository.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.create(CLIENT_ID, request("2026-12-10T11:30:00Z", 2))).isSameAs(other);
    }

    @Test
    void listsReservationsOfTheClient() {
        Reservation reservation = reservation("2026-12-11T10:00:00Z", "2026-12-11T12:00:00Z");
        when(reservationRepository.findByClientIdOrderByStartTimeDesc(CLIENT_ID.toString()))
                .thenReturn(List.of(reservation));

        List<ReservationResponse> result = service.getForClient(CLIENT_ID);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().startTime()).isEqualTo(Instant.parse("2026-12-11T10:00:00Z"));
    }

    @Test
    void cancelsUpcomingReservation() {
        Reservation reservation = reservation("2026-12-11T10:00:00Z", "2026-12-11T12:00:00Z");
        UUID id = UUID.randomUUID();
        when(reservationRepository.findByIdAndClientId(id, CLIENT_ID.toString())).thenReturn(Optional.of(reservation));

        service.cancel(CLIENT_ID, id);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    void cancelsOngoingReservation() {
        Reservation reservation = reservation("2026-12-10T10:00:00Z", "2026-12-10T12:00:00Z");
        UUID id = UUID.randomUUID();
        when(reservationRepository.findByIdAndClientId(id, CLIENT_ID.toString())).thenReturn(Optional.of(reservation));

        service.cancel(CLIENT_ID, id);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    void cannotCancelFinishedReservation() {
        Reservation reservation = reservation("2026-12-10T08:00:00Z", "2026-12-10T10:00:00Z");
        UUID id = UUID.randomUUID();
        when(reservationRepository.findByIdAndClientId(id, CLIENT_ID.toString())).thenReturn(Optional.of(reservation));

        assertError(() -> service.cancel(CLIENT_ID, id), ErrorCode.RESERVATION_ALREADY_FINISHED);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.ACTIVE);
    }

    @Test
    void cannotCancelTwice() {
        Reservation reservation = reservation("2026-12-11T10:00:00Z", "2026-12-11T12:00:00Z");
        reservation.cancel();
        UUID id = UUID.randomUUID();
        when(reservationRepository.findByIdAndClientId(id, CLIENT_ID.toString())).thenReturn(Optional.of(reservation));

        assertError(() -> service.cancel(CLIENT_ID, id), ErrorCode.RESERVATION_ALREADY_CANCELLED);
    }

    @Test
    void someoneElsesOrMissingReservationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(reservationRepository.findByIdAndClientId(id, CLIENT_ID.toString())).thenReturn(Optional.empty());

        assertError(() -> service.cancel(CLIENT_ID, id), ErrorCode.RESERVATION_NOT_FOUND);
    }

    @Test
    void bookedSlotsMarkOnlyOwnReservationsAsMine() {
        Reservation mine = reservation("2026-12-11T10:00:00Z", "2026-12-11T12:00:00Z");
        Reservation someoneElses = new Reservation(charger, UUID.randomUUID().toString(),
                Instant.parse("2026-12-11T14:00:00Z"), Instant.parse("2026-12-11T15:00:00Z"), NOW);
        Instant from = Instant.parse("2026-12-11T00:00:00Z");
        Instant to = Instant.parse("2026-12-12T00:00:00Z");
        when(chargerRepository.existsById(1L)).thenReturn(true);
        when(reservationRepository.findInRange(1L, ReservationStatus.ACTIVE, from, to))
                .thenReturn(List.of(mine, someoneElses));

        List<BookedSlotResponse> slots = service.getBookedSlots(1L, from, to, CLIENT_ID);

        assertThat(slots).extracting(BookedSlotResponse::mine).containsExactly(true, false);
        assertThat(slots.get(1).startTime()).isEqualTo(Instant.parse("2026-12-11T14:00:00Z"));
    }

    @Test
    void bookedSlotsRejectRangeWhereToIsNotAfterFrom() {
        Instant time = Instant.parse("2026-12-11T00:00:00Z");

        assertError(() -> service.getBookedSlots(1L, time, time, CLIENT_ID), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void bookedSlotsRejectRangeLongerThan31Days() {
        assertError(() -> service.getBookedSlots(1L, Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2027-01-02T00:00:00Z"), CLIENT_ID), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void bookedSlotsOfUnknownChargerGive404() {
        when(chargerRepository.existsById(99L)).thenReturn(false);

        assertError(() -> service.getBookedSlots(99L, Instant.parse("2026-12-11T00:00:00Z"),
                Instant.parse("2026-12-12T00:00:00Z"), CLIENT_ID), ErrorCode.CHARGER_NOT_FOUND);
    }

    private Reservation reservation(String start, String end) {
        return new Reservation(charger, CLIENT_ID.toString(), Instant.parse(start), Instant.parse(end), NOW);
    }

    private CreateReservationRequest request(String start, int hours) {
        return new CreateReservationRequest(1L, Instant.parse(start), hours);
    }

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo(expected);
    }
}
