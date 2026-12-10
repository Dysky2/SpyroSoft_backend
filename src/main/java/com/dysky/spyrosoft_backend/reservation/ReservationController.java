package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private static final String CLIENT_ID_HEADER = "X-Client-Id";

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    public ResponseEntity<ReservationResponse> create(
            @RequestHeader(value = CLIENT_ID_HEADER, required = false) String clientId,
            @Valid @RequestBody CreateReservationRequest request) {
        ReservationResponse created = reservationService.create(parseClientId(clientId), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * The header is read as a plain string and checked here, so a missing or malformed id
     * gives one clear error code instead of Spring's generic binding errors.
     */
    private UUID parseClientId(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_CLIENT_ID, "Header " + CLIENT_ID_HEADER + " is required.");
        }
        try {
            return UUID.fromString(clientId.trim());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.INVALID_CLIENT_ID, "Header " + CLIENT_ID_HEADER + " must be a UUID.");
        }
    }
}
