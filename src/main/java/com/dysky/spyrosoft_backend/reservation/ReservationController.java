package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.client.ClientIdFilter;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    public ResponseEntity<ReservationResponse> create(
            @RequestAttribute(ClientIdFilter.REQUEST_ATTRIBUTE) UUID clientId,
            @Valid @RequestBody CreateReservationRequest request) {
        ReservationResponse created = reservationService.create(clientId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public List<ReservationResponse> getMine(@RequestAttribute(ClientIdFilter.REQUEST_ATTRIBUTE) UUID clientId) {
        return reservationService.getForClient(clientId);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@RequestAttribute(ClientIdFilter.REQUEST_ATTRIBUTE) UUID clientId,
                                       @PathVariable UUID id) {
        reservationService.cancel(clientId, id);
        return ResponseEntity.noContent().build();
    }
}
