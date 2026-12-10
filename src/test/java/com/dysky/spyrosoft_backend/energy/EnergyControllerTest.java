package com.dysky.spyrosoft_backend.energy;

import com.dysky.spyrosoft_backend.common.error.ApiException;
import com.dysky.spyrosoft_backend.common.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EnergyController.class)
class EnergyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EnergyService energyService;

    @Test
    void returnsChargingWindow() throws Exception {
        when(energyService.findBestChargingWindow(3, null)).thenReturn(new ChargingWindow(
                Instant.parse("2026-12-11T01:00:00Z"), Instant.parse("2026-12-11T04:00:00Z"), 71.3));

        mockMvc.perform(get("/api/energy/charging-window").param("hours", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.start").value("2026-12-11T01:00:00Z"))
                .andExpect(jsonPath("$.end").value("2026-12-11T04:00:00Z"))
                .andExpect(jsonPath("$.cleanEnergyPercent").value(71.3));
    }

    @Test
    void hoursOutOfRangeGives400WithCode() throws Exception {
        when(energyService.findBestChargingWindow(anyInt(), isNull()))
                .thenThrow(new ApiException(ErrorCode.VALIDATION_FAILED, "Charging time must be between 1 and 6 hours."));

        mockMvc.perform(get("/api/energy/charging-window").param("hours", "7"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void missingHoursGives400() throws Exception {
        mockMvc.perform(get("/api/energy/charging-window"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.hours").value("is required"));
    }

    @Test
    void hoursThatIsNotANumberGives400() throws Exception {
        mockMvc.perform(get("/api/energy/charging-window").param("hours", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.hours").value("has an invalid format"));
    }
}
