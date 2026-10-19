package com.example.presencencl_backend.dto.parametres;

import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

/**
 * Horaire d'un jour. Heures au format "HH:mm".
 *
 * @param limiteArriveeEffective heure apres laquelle l'arrivee est refusee (limite saisie, sinon heure de fin)
 */
public record HoraireJourResponse(
        JourSemaine jour,
        TypeJour typeJour,
        @JsonFormat(pattern = "HH:mm") LocalTime heureDebut,
        @JsonFormat(pattern = "HH:mm") LocalTime heureFin,
        @JsonFormat(pattern = "HH:mm") LocalTime pauseDebut,
        @JsonFormat(pattern = "HH:mm") LocalTime pauseFin,
        @JsonFormat(pattern = "HH:mm") LocalTime heureLimiteArrivee,
        @JsonFormat(pattern = "HH:mm") LocalTime limiteArriveeEffective
) {

    public static HoraireJourResponse depuis(HoraireJour h) {
        return new HoraireJourResponse(
                h.getJour(),
                h.getTypeJour(),
                h.getHeureDebut(),
                h.getHeureFin(),
                h.getPauseDebut(),
                h.getPauseFin(),
                h.getHeureLimiteArrivee(),
                h.limiteArriveeEffective()
        );
    }
}
