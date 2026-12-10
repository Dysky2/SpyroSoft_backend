package com.dysky.spyrosoft_backend.energy;

import java.time.Instant;
import java.util.Map;

/**
 * One half-hour interval of the generation mix: fuel name -> share in percent.
 */
public record GenerationInterval(Instant from, Instant to, Map<String, Double> mix) {
}
