package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.client.ClientIdFilter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Lives in the reservation package although the path starts with /api/chargers,
 * so that the charger package does not depend on reservations.
 */
@RestController
public class ChargerScheduleController {

    private final ReservationService reservationService;

    public ChargerScheduleController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @GetMapping("/api/chargers/{chargerId}/reservations")
    public List<BookedSlotResponse> getBookedSlots(@PathVariable Long chargerId,
                                                   @RequestParam Instant from,
                                                   @RequestParam Instant to,
                                                   @RequestAttribute(ClientIdFilter.REQUEST_ATTRIBUTE) UUID clientId) {
        return reservationService.getBookedSlots(chargerId, from, to, clientId);
    }
}
