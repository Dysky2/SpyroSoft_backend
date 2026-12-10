package com.dysky.spyrosoft_backend.reservation;

import com.dysky.spyrosoft_backend.client.ClientIdFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChargerScheduleController.class)
class ChargerScheduleControllerTest {

    private static final UUID CLIENT_ID = UUID.fromString("3f2b8c1e-6a4d-4c4e-9a51-2d7f0e8b9c10");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationService reservationService;

    @Test
    void returnsBookedSlotsWithoutOwner() throws Exception {
        Instant from = Instant.parse("2026-12-11T00:00:00Z");
        Instant to = Instant.parse("2026-12-12T00:00:00Z");
        when(reservationService.getBookedSlots(1L, from, to, CLIENT_ID)).thenReturn(List.of(
                new BookedSlotResponse(Instant.parse("2026-12-11T10:00:00Z"), Instant.parse("2026-12-11T12:30:00Z"), true)));

        mockMvc.perform(get("/api/chargers/1/reservations")
                        .param("from", "2026-12-11T00:00:00Z").param("to", "2026-12-12T00:00:00Z")
                        .cookie(new Cookie(ClientIdFilter.COOKIE_NAME, CLIENT_ID.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].startTime").value("2026-12-11T10:00:00Z"))
                .andExpect(jsonPath("$[0].endTime").value("2026-12-11T12:30:00Z"))
                .andExpect(jsonPath("$[0].mine").value(true))
                .andExpect(jsonPath("$[0].clientId").doesNotExist());
    }

    @Test
    void missingRangeGives400() throws Exception {
        mockMvc.perform(get("/api/chargers/1/reservations").param("from", "2026-12-11T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.to").value("is required"));
    }
}
