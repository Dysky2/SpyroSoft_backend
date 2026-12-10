package com.dysky.spyrosoft_backend.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReservationController.class)
class ReservationControllerTest {

    private static final String CLIENT_ID = "3f2b8c1e-6a4d-4c4e-9a51-2d7f0e8b9c10";
    private static final String VALID_BODY = """
            {"chargerId": 1, "startTime": "2026-12-11T10:30:00Z", "durationHours": 2}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationService reservationService;

    @Test
    void createsReservation() throws Exception {
        UUID id = UUID.randomUUID();
        when(reservationService.create(eq(UUID.fromString(CLIENT_ID)), any())).thenReturn(new ReservationResponse(
                id, 1L, Instant.parse("2026-12-11T10:30:00Z"), Instant.parse("2026-12-11T12:30:00Z"),
                ReservationStatus.ACTIVE, Instant.parse("2026-12-10T09:15:42Z")));

        mockMvc.perform(post("/api/reservations").header("X-Client-Id", CLIENT_ID)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.endTime").value("2026-12-11T12:30:00Z"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void durationOutOfRangeGives400WithFieldError() throws Exception {
        String body = """
                {"chargerId": 1, "startTime": "2026-12-11T10:30:00Z", "durationHours": 7}
                """;

        mockMvc.perform(post("/api/reservations").header("X-Client-Id", CLIENT_ID)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.durationHours").exists());
    }

    @Test
    void missingFieldsGive400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/reservations").header("X-Client-Id", CLIENT_ID)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.chargerId").exists())
                .andExpect(jsonPath("$.errors.startTime").exists())
                .andExpect(jsonPath("$.errors.durationHours").exists());
    }

    @Test
    void missingClientIdGives400() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLIENT_ID"));
    }

    @Test
    void clientIdThatIsNotUuidGives400() throws Exception {
        mockMvc.perform(post("/api/reservations").header("X-Client-Id", "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLIENT_ID"));
    }
}
