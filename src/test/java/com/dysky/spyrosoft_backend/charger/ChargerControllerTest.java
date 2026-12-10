package com.dysky.spyrosoft_backend.charger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChargerController.class)
class ChargerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChargerService chargerService;

    @Test
    void returnsAllChargers() throws Exception {
        when(chargerService.getAll()).thenReturn(List.of(
                new ChargerResponse(1L, "LDN-01", "King's Cross Rapid Hub", "1 Pancras Square, London"),
                new ChargerResponse(2L, "MAN-01", "MediaCity Charging Bay", "MediaCityUK, Salford, Manchester")));

        mockMvc.perform(get("/api/chargers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].code").value("LDN-01"))
                .andExpect(jsonPath("$[0].name").value("King's Cross Rapid Hub"))
                .andExpect(jsonPath("$[0].location").value("1 Pancras Square, London"));
    }
}
