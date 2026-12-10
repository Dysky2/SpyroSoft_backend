package com.dysky.spyrosoft_backend.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Machine-readable error codes returned in the "code" field of every error response.
 * The frontend translates messages by code, so existing codes must not be renamed.
 */
@Getter
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Request validation failed"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Not found"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    RESERVATION_IN_PAST(HttpStatus.BAD_REQUEST, "Reservation in the past"),
    CHARGER_NOT_FOUND(HttpStatus.NOT_FOUND, "Charger not found"),
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Reservation not found"),
    RESERVATION_CONFLICT(HttpStatus.CONFLICT, "Reservation conflict"),
    RESERVATION_ALREADY_CANCELLED(HttpStatus.CONFLICT, "Reservation already cancelled"),
    RESERVATION_ALREADY_FINISHED(HttpStatus.CONFLICT, "Reservation already finished"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error"),
    ENERGY_DATA_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Energy data unavailable");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }
}
