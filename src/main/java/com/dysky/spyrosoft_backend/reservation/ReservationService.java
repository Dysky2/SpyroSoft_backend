package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.charger.Charger;
import com.dysky.spyrosoft_backend.charger.ChargerRepository;
import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ReservationService {

    private static final long HALF_HOUR_SECONDS = 30 * 60;
    private static final String OVERLAP_CONSTRAINT = "ex_reservation_no_overlap";

    private final ReservationRepository reservationRepository;
    private final ChargerRepository chargerRepository;
    private final Clock clock;

    public ReservationService(ReservationRepository reservationRepository, ChargerRepository chargerRepository,
                              Clock clock) {
        this.reservationRepository = reservationRepository;
        this.chargerRepository = chargerRepository;
        this.clock = clock;
    }

    /**
     * Rules: start on the hour or half past, not in the past, 1-6 full hours (checked on the request),
     * the charger must exist and the slot must not overlap another active reservation of that charger.
     */
    @Transactional
    public ReservationResponse create(UUID clientId, CreateReservationRequest request) {
        Instant start = request.startTime();
        Instant end = start.plus(Duration.ofHours(request.durationHours()));
        Instant now = clock.instant();

        if (start.getEpochSecond() % HALF_HOUR_SECONDS != 0 || start.getNano() != 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Reservation must start on the hour or half past.");
        }
        if (start.isBefore(now)) {
            throw new ApiException(ErrorCode.RESERVATION_IN_PAST, "Reservation cannot start in the past.");
        }

        Charger charger = chargerRepository.findById(request.chargerId())
                .orElseThrow(() -> new ApiException(ErrorCode.CHARGER_NOT_FOUND,
                        "Charger " + request.chargerId() + " does not exist."));

        if (reservationRepository.existsOverlapping(charger.getId(), ReservationStatus.ACTIVE, start, end)) {
            throw new ApiException(ErrorCode.RESERVATION_CONFLICT, "This charger is already booked at that time.");
        }

        Reservation reservation = new Reservation(charger, clientId.toString(), start, end, now);
        return ReservationResponse.from(saveOrConflict(reservation));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> getForClient(UUID clientId) {
        return reservationRepository.findByClientIdOrderByStartTimeDesc(clientId.toString()).stream()
                .map(ReservationResponse::from)
                .toList();
    }

    /**
     * Upcoming and ongoing reservations can be cancelled; cancelled or finished ones cannot.
     * Someone else's reservation is reported as not found, so the API does not reveal that it exists.
     */
    @Transactional
    public void cancel(UUID clientId, UUID reservationId) {
        Reservation reservation = reservationRepository.findByIdAndClientId(reservationId, clientId.toString())
                .orElseThrow(() -> new ApiException(ErrorCode.RESERVATION_NOT_FOUND, "Reservation does not exist."));

        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            throw new ApiException(ErrorCode.RESERVATION_ALREADY_CANCELLED, "Reservation is already cancelled.");
        }
        if (!reservation.getEndTime().isAfter(clock.instant())) {
            throw new ApiException(ErrorCode.RESERVATION_ALREADY_FINISHED,
                    "Reservation has already finished and cannot be cancelled.");
        }
        reservation.cancel();
    }

    /**
     * The overlap check above cannot stop two requests for the same slot sent at the same moment:
     * both see a free slot. The database exclusion constraint rejects the second one, and here
     * that rejection becomes the same 409 as a normal conflict. saveAndFlush makes the insert
     * happen now, so the error is thrown inside this method and not later at commit.
     */
    private Reservation saveOrConflict(Reservation reservation) {
        try {
            return reservationRepository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            String cause = NestedExceptionUtils.getMostSpecificCause(ex).getMessage();
            if (cause != null && cause.contains(OVERLAP_CONSTRAINT)) {
                throw new ApiException(ErrorCode.RESERVATION_CONFLICT, "This charger is already booked at that time.");
            }
            throw ex;
        }
    }
}
