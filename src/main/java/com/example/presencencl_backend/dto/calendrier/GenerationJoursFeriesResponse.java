package com.example.presencencl_backend.dto.calendrier;

import java.util.List;

/**
 * Resultat de la generation des jours feries officiels d'une annee.
 *
 * @param crees   jours crees par cette generation
 * @param ignores jours deja presents (ou date occupee), avec la raison
 */
public record GenerationJoursFeriesResponse(
        int annee,
        List<JourFerieResponse> crees,
        List<String> ignores
) {
}
