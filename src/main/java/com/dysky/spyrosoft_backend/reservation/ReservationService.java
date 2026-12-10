package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.charger.Charger;
import com.dysky.spyrosoft_backend.charger.ChargerRepository;
import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class ReservationService {

    private static final long HALF_HOUR_SECONDS = 30 * 60;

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
        return ReservationResponse.from(reservationRepository.save(reservation));
    }
}
