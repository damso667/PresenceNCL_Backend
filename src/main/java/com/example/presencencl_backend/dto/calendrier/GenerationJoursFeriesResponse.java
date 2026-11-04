package com.example.presencencl_backend.dto.calendrier;

import java.util.List;

/**
 * Resultat de la generation des jours feries officiels d'une annee.
 *
 * @param crees                jours crees par cette generation
 * @param ignores              jours deja presents (ou date occupee), avec la raison
 * @param calendrierDisponible false si l'application ne connait pas le calendrier officiel du pays de l'entreprise
 *                             (rien n'est genere : l'admin saisit ses jours feries manuellement)
 */
public record GenerationJoursFeriesResponse(
        int annee,
        List<JourFerieResponse> crees,
        List<String> ignores,
        boolean calendrierDisponible
) {

    public static final String MESSAGE_CALENDRIER_INDISPONIBLE =
            "Aucun calendrier officiel pour ce pays : ajoutez vos jours fériés manuellement";

    /** Generation effectuee avec le calendrier officiel du pays. */
    public GenerationJoursFeriesResponse(int annee, List<JourFerieResponse> crees, List<String> ignores) {
        this(annee, crees, ignores, true);
    }

    /** Pays sans calendrier officiel connu : aucun jour genere. */
    public static GenerationJoursFeriesResponse sansCalendrier(int annee) {
        return new GenerationJoursFeriesResponse(annee, List.of(), List.of(MESSAGE_CALENDRIER_INDISPONIBLE), false);
    }
}
