package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.client.ClientIdFilter;
import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReservationController.class)
class ReservationControllerTest {

    private static final UUID CLIENT_ID = UUID.fromString("3f2b8c1e-6a4d-4c4e-9a51-2d7f0e8b9c10");
    private static final Cookie CLIENT_COOKIE = new Cookie(ClientIdFilter.COOKIE_NAME, CLIENT_ID.toString());
    private static final String VALID_BODY = """
            {"chargerId": 1, "startTime": "2026-12-11T10:30:00Z", "durationHours": 2}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationService reservationService;

    @Test
    void createsReservationForClientFromCookie() throws Exception {
        UUID id = UUID.randomUUID();
        when(reservationService.create(eq(CLIENT_ID), any())).thenReturn(new ReservationResponse(
                id, 1L, Instant.parse("2026-12-11T10:30:00Z"), Instant.parse("2026-12-11T12:30:00Z"),
                ReservationStatus.ACTIVE, Instant.parse("2026-12-10T09:15:42Z")));

        mockMvc.perform(post("/api/reservations").cookie(CLIENT_COOKIE)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.endTime").value("2026-12-11T12:30:00Z"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void bookedSlotGives409WithCode() throws Exception {
        when(reservationService.create(eq(CLIENT_ID), any())).thenThrow(
                new ApiException(ErrorCode.RESERVATION_CONFLICT, "This charger is already booked at that time."));

        mockMvc.perform(post("/api/reservations").cookie(CLIENT_COOKIE)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CONFLICT"))
                .andExpect(jsonPath("$.detail").value("This charger is already booked at that time."));
    }

    @Test
    void unknownChargerGives404WithCode() throws Exception {
        when(reservationService.create(eq(CLIENT_ID), any())).thenThrow(
                new ApiException(ErrorCode.CHARGER_NOT_FOUND, "Charger 1 does not exist."));

        mockMvc.perform(post("/api/reservations").cookie(CLIENT_COOKIE)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHARGER_NOT_FOUND"));
    }

    @Test
    void malformedJsonGives400WithCode() throws Exception {
        mockMvc.perform(post("/api/reservations").cookie(CLIENT_COOKIE)
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void firstRequestWithoutCookieGetsNewClientIdCookie() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(cookie().exists(ClientIdFilter.COOKIE_NAME))
                .andExpect(cookie().httpOnly(ClientIdFilter.COOKIE_NAME, true));
    }

    @Test
    void listsMyReservations() throws Exception {
        when(reservationService.getForClient(CLIENT_ID)).thenReturn(List.of(new ReservationResponse(
                UUID.randomUUID(), 1L, Instant.parse("2026-12-11T10:30:00Z"), Instant.parse("2026-12-11T12:30:00Z"),
                ReservationStatus.CANCELLED, Instant.parse("2026-12-10T09:15:42Z"))));

        mockMvc.perform(get("/api/reservations").cookie(CLIENT_COOKIE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"));
    }

    @Test
    void cancelGives204() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete("/api/reservations/" + id).cookie(CLIENT_COOKIE))
                .andExpect(status().isNoContent());

        verify(reservationService).cancel(CLIENT_ID, id);
    }

    @Test
    void cancelOfUnknownReservationGives404() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new ApiException(ErrorCode.RESERVATION_NOT_FOUND, "Reservation does not exist."))
                .when(reservationService).cancel(CLIENT_ID, id);

        mockMvc.perform(delete("/api/reservations/" + id).cookie(CLIENT_COOKIE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    @Test
    void cancelWithIdThatIsNotUuidGives400() throws Exception {
        mockMvc.perform(delete("/api/reservations/abc").cookie(CLIENT_COOKIE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").value("has an invalid format"));
    }

    @Test
    void durationOutOfRangeGives400WithFieldError() throws Exception {
        String body = """
                {"chargerId": 1, "startTime": "2026-12-11T10:30:00Z", "durationHours": 7}
                """;

        mockMvc.perform(post("/api/reservations").cookie(CLIENT_COOKIE)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.durationHours").exists());
    }

    @Test
    void missingFieldsGive400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/reservations").cookie(CLIENT_COOKIE)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.chargerId").exists())
                .andExpect(jsonPath("$.errors.startTime").exists())
                .andExpect(jsonPath("$.errors.durationHours").exists());
    }
}
