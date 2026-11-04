package com.example.presencencl_backend.dto.parametres;

import com.example.presencencl_backend.enumerate.JourSemaine;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Parametres de l'entreprise et horaires de la semaine.
 *
 * @param pays                         code pays ISO alpha-2 de l'entreprise (CM si non renseigne)
 * @param calendrierOfficielDisponible vrai si les jours feries officiels du pays peuvent etre generes
 * @param aujourdhui                   date et heure actuelles dans le fuseau de l'entreprise, avec l'horaire du jour
 */
public record ParametresResponse(
        String nomEntreprise,
        String fuseauHoraire,
        String pays,
        boolean calendrierOfficielDisponible,
        int toleranceRetardMinutes,
        List<HoraireJourResponse> semaine,
        Aujourdhui aujourdhui
) {

    public record Aujourdhui(
            LocalDate date,
            @JsonFormat(pattern = "HH:mm") LocalTime heure,
            JourSemaine jour,
            HoraireJourResponse horaire
    ) {
    }
}
