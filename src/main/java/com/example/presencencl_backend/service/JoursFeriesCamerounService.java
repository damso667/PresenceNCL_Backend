package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.dto.calendrier.JourFerieResponse;
import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.OrigineJourFerie;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.JourFerieRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Jours feries officiels du Cameroun.
 * <ul>
 *     <li>dates fixes : Jour de l'An, Fete de la Jeunesse, Fete du Travail, Fete nationale, Assomption, Noel ;</li>
 *     <li>calcules a partir de Paques : Vendredi saint (Paques - 2 j), Ascension (Paques + 39 j) ;</li>
 *     <li>NON generes : fin du Ramadan (Djoulde Soumae) et Tabaski. Leur date depend de l'observation de la lune
 *         et est annoncee par le gouvernement : l'admin les saisit chaque annee avec l'origine OFFICIEL.</li>
 * </ul>
 * La generation ne revient jamais sur une decision de l'admin : un jour deja genere pour l'annee (meme deplace
 * ou desactive) n'est pas recree, et une date deja occupee par une saisie manuelle est laissee telle quelle.
 */
@Service
@RequiredArgsConstructor
public class JoursFeriesCamerounService {

    public static final int ANNEE_MIN = 2000;
    public static final int ANNEE_MAX = 2100;

    private final JourFerieRepository jourFerieRepository;
    private final AuditService auditService;

    /** Jour ferie officiel calcule pour une annee. */
    public record JourOfficiel(String code, LocalDate date, String libelle) {
    }

    public static List<JourOfficiel> pour(int annee) {
        LocalDate paques = dimancheDePaques(annee);
        return List.of(
                new JourOfficiel("JOUR_AN", LocalDate.of(annee, 1, 1), "Jour de l'An"),
                new JourOfficiel("FETE_JEUNESSE", LocalDate.of(annee, 2, 11), "Fête de la Jeunesse"),
                new JourOfficiel("VENDREDI_SAINT", paques.minusDays(2), "Vendredi saint"),
                new JourOfficiel("FETE_TRAVAIL", LocalDate.of(annee, 5, 1), "Fête du Travail"),
                new JourOfficiel("FETE_NATIONALE", LocalDate.of(annee, 5, 20), "Fête nationale"),
                new JourOfficiel("ASCENSION", paques.plusDays(39), "Ascension"),
                new JourOfficiel("ASSOMPTION", LocalDate.of(annee, 8, 15), "Assomption"),
                new JourOfficiel("NOEL", LocalDate.of(annee, 12, 25), "Noël")
        );
    }

    /**
     * Cree les jours officiels manquants de l'annee.
     *
     * @param adminId administrateur a l'origine de la demande, ou null pour la generation au demarrage
     */
    @Transactional
    public GenerationJoursFeriesResponse generer(UUID adminId, int annee) {
        if (annee < ANNEE_MIN || annee > ANNEE_MAX) {
            throw new ApiException(CodeErreur.PERIODE_INVALIDE,
                    "L'année doit être comprise entre " + ANNEE_MIN + " et " + ANNEE_MAX);
        }
        List<JourFerieResponse> crees = new ArrayList<>();
        List<String> ignores = new ArrayList<>();
        for (JourOfficiel officiel : pour(annee)) {
            if (jourFerieRepository.existsByCodeAndAnnee(officiel.code(), annee)) {
                ignores.add(officiel.libelle() + " : déjà généré (conservé tel que l'admin l'a laissé)");
                continue;
            }
            // ex : l'Ascension peut tomber un 1er mai (2008) ou un 20 mai (2004) : le jour est deja chome
            var memeDate = jourFerieRepository.findByDate(officiel.date());
            if (memeDate.isPresent()) {
                ignores.add(officiel.libelle() + " : tombe le " + officiel.date() + ", même jour que « "
                        + memeDate.get().getLibelle() + " » (déjà férié)");
                continue;
            }
            JourFerie jour = new JourFerie();
            jour.setDate(officiel.date());
            jour.setLibelle(officiel.libelle());
            jour.setOrigine(OrigineJourFerie.OFFICIEL);
            jour.setCode(officiel.code());
            jour.setAnnee(annee);
            jour.setActif(true);
            jourFerieRepository.save(jour);
            crees.add(JourFerieResponse.depuis(jour));
        }
        if (!crees.isEmpty()) {
            auditService.enregistrer(ActionAudit.JOURS_FERIES_GENERES, adminId, null,
                    annee + " : " + crees.size() + " jour(s) férié(s) officiel(s) créé(s)");
        }
        return new GenerationJoursFeriesResponse(annee, crees, ignores);
    }

    /** Algorithme de Meeus/Jones/Butcher (calendrier gregorien). */
    static LocalDate dimancheDePaques(int annee) {
        int a = annee % 19;
        int b = annee / 100;
        int c = annee % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mois = (h + l - 7 * m + 114) / 31;
        int jour = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(annee, mois, jour);
    }
}
