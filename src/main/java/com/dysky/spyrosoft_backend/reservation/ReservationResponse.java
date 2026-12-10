package com.dysky.spyrosoft_backend.reservation;

import java.time.Instant;
import java.util.UUID;

public record ReservationResponse(UUID id, Long chargerId, Instant startTime, Instant endTime,
                                  ReservationStatus status, Instant createdAt) {

    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(reservation.getId(), reservation.getCharger().getId(),
                reservation.getStartTime(), reservation.getEndTime(), reservation.getStatus(),
                reservation.getCreatedAt());
    }
}
