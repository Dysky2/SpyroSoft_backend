package com.dysky.spyrosoft_backend.reservation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record CreateReservationRequest(
        @NotNull Long chargerId,
        @NotNull Instant startTime,
        @NotNull @Min(1) @Max(6) Integer durationHours) {
}
