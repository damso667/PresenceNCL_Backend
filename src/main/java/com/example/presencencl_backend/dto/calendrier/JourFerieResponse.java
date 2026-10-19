package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.enumerate.OrigineJourFerie;

import java.time.LocalDate;
import java.util.UUID;

/**
 * @param automatique true si le jour a ete genere automatiquement (jour officiel calcule)
 */
public record JourFerieResponse(UUID id, LocalDate date, String libelle, boolean actif,
                                OrigineJourFerie origine, boolean automatique) {
    public static JourFerieResponse depuis(JourFerie jour) {
        OrigineJourFerie origine = jour.getOrigine() == null ? OrigineJourFerie.ENTREPRISE : jour.getOrigine();
        return new JourFerieResponse(jour.getId(), jour.getDate(), jour.getLibelle(), jour.isActif(),
                origine, jour.estGenereAutomatiquement());
    }
}
