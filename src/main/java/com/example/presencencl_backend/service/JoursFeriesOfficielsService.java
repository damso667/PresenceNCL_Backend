package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Point d'entree unique de la generation des jours feries officiels : choisit le calendrier selon le pays de
 * l'entreprise courante. Seul le Cameroun (CM) est connu aujourd'hui ; pour un autre pays, rien n'est genere et
 * la reponse l'indique ({@code calendrierDisponible = false}) : l'admin saisit ses jours feries manuellement.
 */
@Service
@RequiredArgsConstructor
public class JoursFeriesOfficielsService {

    public static final String PAYS_CAMEROUN = "CM";

    private final EntrepriseService entrepriseService;
    private final JoursFeriesCamerounService joursFeriesCamerounService;

    /** Vrai si l'application sait generer les jours feries officiels de ce pays (code ISO alpha-2). */
    public static boolean calendrierDisponible(String pays) {
        return PAYS_CAMEROUN.equals(pays);
    }

    /**
     * Genere les jours officiels manquants de l'annee pour le pays de l'entreprise courante.
     *
     * @param acteurId administrateur a l'origine de la demande, ou null pour une generation automatique
     */
    @Transactional
    public GenerationJoursFeriesResponse generer(UUID acteurId, int annee) {
        return generer(acteurId, annee, entrepriseService.courante().paysOuDefaut());
    }

    /** Meme generation quand le pays est deja connu (creation d'entreprise, generation annuelle). */
    @Transactional
    public GenerationJoursFeriesResponse generer(UUID acteurId, int annee, String pays) {
        if (annee < JoursFeriesCamerounService.ANNEE_MIN || annee > JoursFeriesCamerounService.ANNEE_MAX) {
            throw new ApiException(CodeErreur.PERIODE_INVALIDE, "L'année doit être comprise entre "
                    + JoursFeriesCamerounService.ANNEE_MIN + " et " + JoursFeriesCamerounService.ANNEE_MAX);
        }
        if (PAYS_CAMEROUN.equals(pays)) {
            return joursFeriesCamerounService.generer(acteurId, annee);
        }
        return GenerationJoursFeriesResponse.sansCalendrier(annee);
    }
}
