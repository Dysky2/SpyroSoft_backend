package com.dysky.spyrosoft_backend.reservation;

import java.time.Instant;

/**
 * A booked slot for the calendar view. It does not say who booked it, only whether it is
 * the current client's own reservation.
 */
public record BookedSlotResponse(Instant startTime, Instant endTime, boolean mine) {
}
