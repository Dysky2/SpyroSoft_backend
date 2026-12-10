package com.dysky.spyrosoft_backend.energy;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/energy")
public class EnergyController {

    private final EnergyService energyService;

    public EnergyController(EnergyService energyService) {
        this.energyService = energyService;
    }

    @GetMapping("/mix")
    public List<DailyEnergyMix> getMix() {
        return energyService.getMixForThreeDays();
    }

    @GetMapping("/charging-window")
    public ChargingWindow getChargingWindow(@RequestParam int hours,
                                            @RequestParam(required = false) Instant from) {
        return energyService.findBestChargingWindow(hours, from);
    }
}
