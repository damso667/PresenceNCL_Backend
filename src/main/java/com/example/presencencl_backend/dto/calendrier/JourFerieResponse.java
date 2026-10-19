package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.entity.JourFerie;

import java.time.LocalDate;
import java.util.UUID;

public record JourFerieResponse(UUID id, LocalDate date, String libelle, boolean actif) {
    public static JourFerieResponse depuis(JourFerie jour) {
        return new JourFerieResponse(jour.getId(), jour.getDate(), jour.getLibelle(), jour.isActif());
    }
}
