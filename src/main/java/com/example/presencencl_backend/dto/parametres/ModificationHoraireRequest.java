package com.example.presencencl_backend.dto.parametres;

import com.example.presencencl_backend.enumerate.TypeJour;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

/**
 * Modification de l'horaire d'un jour (PUT : envoyer tous les champs). Heures au format "HH:mm".
 * <ul>
 *     <li>REPOS : les heures sont ignorees et effacees ;</li>
 *     <li>TRAVAILLE / SUR_CONVOCATION : heureDebut et heureFin obligatoires ;
 *         pause optionnelle (les deux heures ou aucune) ; heureLimiteArrivee optionnelle (sinon = heureFin).</li>
 * </ul>
 */
public record ModificationHoraireRequest(
        @NotNull(message = "Le type de jour est obligatoire (TRAVAILLE, SUR_CONVOCATION ou REPOS)")
        TypeJour typeJour,
        LocalTime heureDebut,
        LocalTime heureFin,
        LocalTime pauseDebut,
        LocalTime pauseFin,
        LocalTime heureLimiteArrivee
) {
}
