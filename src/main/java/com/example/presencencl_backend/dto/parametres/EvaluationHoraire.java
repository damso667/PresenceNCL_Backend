package com.example.presencencl_backend.dto.parametres;

import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.enumerate.TypePointage;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Resultat de la comparaison d'une heure de pointage avec l'horaire du jour.
 *
 * @param minutes     selon le statut : minutes d'avance, de retard, de depart anticipe ou apres l'heure de fin (0 sinon)
 * @param explication phrase lisible pour l'admin et les rapports
 */
public record EvaluationHoraire(
        LocalDate date,
        JourSemaine jour,
        TypeJour typeJour,
        TypePointage type,
        @JsonFormat(pattern = "HH:mm") LocalTime heure,
        StatutHoraire statut,
        long minutes,
        String explication
) {
}
