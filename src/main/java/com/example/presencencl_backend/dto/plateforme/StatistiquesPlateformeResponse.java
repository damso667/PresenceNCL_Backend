package com.example.presencencl_backend.dto.plateforme;

import java.time.LocalDate;
import java.util.List;

/**
 * Activite de toute la plateforme (somme des entreprises) : pointages par jour (fuseau de la plateforme,
 * Africa/Douala) et compteurs globaux. Aucune donnee personnelle.
 */
public record StatistiquesPlateformeResponse(List<Jour> jours, long entreprisesActives, long entreprisesSuspendues,
                                             long employesActifs) {

    public record Jour(LocalDate date, long pointages) {
    }
}
