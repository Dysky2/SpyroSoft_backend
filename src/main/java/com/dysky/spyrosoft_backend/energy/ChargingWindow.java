package com.dysky.spyrosoft_backend.energy;

import java.time.Instant;

public record ChargingWindow(Instant start, Instant end, double cleanEnergyPercent) {
}
