package com.dysky.spyrosoft_backend.charger;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ChargerService {

    private final ChargerRepository chargerRepository;

    public ChargerService(ChargerRepository chargerRepository) {
        this.chargerRepository = chargerRepository;
    }

    @Transactional(readOnly = true)
    public List<ChargerResponse> getAll() {
        return chargerRepository.findAll(Sort.by("code")).stream()
                .map(ChargerResponse::from)
                .toList();
    }
}
