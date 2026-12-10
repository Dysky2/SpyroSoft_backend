package com.dysky.spyrosoft_backend.charger;

public record ChargerResponse(Long id, String code, String name, String location) {

    public static ChargerResponse from(Charger charger) {
        return new ChargerResponse(charger.getId(), charger.getCode(), charger.getName(), charger.getLocation());
    }
}
