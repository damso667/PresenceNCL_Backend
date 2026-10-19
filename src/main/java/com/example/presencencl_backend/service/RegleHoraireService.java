package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.parametres.EvaluationHoraire;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.enumerate.TypePointage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * Moteur de regles horaires : compare une heure de pointage avec l'horaire du jour.
 * Reutilise par le module de pointage. Ne tient pas encore compte des jours feries et conges (module 4).
 * <p>
 * Arrivee (a la minute pres, retard compte depuis l'heure de debut) :
 * <pre>
 *  avant heureDebut                          -> EN_AVANCE         (autorise)
 *  heureDebut .. heureDebut + tolerance      -> A_L_HEURE
 *  apres la tolerance .. limite d'arrivee    -> EN_RETARD         (autorise, ex : pendant la pause)
 *  apres la limite d'arrivee                 -> ARRIVEE_REFUSEE
 * </pre>
 * Depart : avant heureFin -> DEPART_ANTICIPE, sinon DEPART_A_L_HEURE.
 */
@Service
@RequiredArgsConstructor
public class RegleHoraireService {

    private final ParametresService parametresService;

    @Transactional(readOnly = true)
    /** Évalue un événement selon l’horaire configuré, la tolérance et la limite d’arrivée.
     * Une arrivée après la limite est refusée; un départ tardif reste accepté et est évalué comme tel.
     * @param date date locale du pointage
     * @param heurePointage heure locale fournie par l’horloge serveur
     * @param type arrivée ou départ
     * @return statut, écart en minutes et explication destinés au calcul de présence
     */
    public EvaluationHoraire evaluer(LocalDate date, LocalTime heurePointage, TypePointage type) {
        LocalTime heure = heurePointage.truncatedTo(ChronoUnit.MINUTES);
        JourSemaine jour = JourSemaine.depuis(date.getDayOfWeek());
        HoraireJour h = parametresService.horaire(jour);

        if (h.getTypeJour() == TypeJour.REPOS) {
            return resultat(date, jour, h, type, heure, StatutHoraire.JOUR_NON_TRAVAILLE, 0,
                    "Jour de repos : aucun horaire ne s'applique");
        }
        String contexte = h.getTypeJour() == TypeJour.SUR_CONVOCATION ? " (jour sur convocation)" : "";
        return type == TypePointage.ENTREE
                ? evaluerArrivee(date, jour, h, heure, contexte)
                : evaluerDepart(date, jour, h, heure, contexte);
    }

    private EvaluationHoraire evaluerArrivee(LocalDate date, JourSemaine jour, HoraireJour h, LocalTime heure,
                                             String contexte) {
        LocalTime debut = h.getHeureDebut();
        LocalTime limite = h.limiteArriveeEffective();
        int tolerance = parametresService.parametres().getToleranceRetardMinutes();

        if (heure.isBefore(debut)) {
            long avance = minutes(heure, debut);
            return resultat(date, jour, h, TypePointage.ENTREE, heure, StatutHoraire.EN_AVANCE, avance,
                    "Arrivé " + avance + " min avant l'heure de début (" + debut + ")" + contexte);
        }
        long ecart = minutes(debut, heure);
        if (ecart <= tolerance) {
            String detail = ecart == 0 ? "" : " (" + ecart + " min, dans la tolérance de " + tolerance + " min)";
            return resultat(date, jour, h, TypePointage.ENTREE, heure, StatutHoraire.A_L_HEURE, 0,
                    "Arrivé à l'heure" + detail + contexte);
        }
        if (!heure.isAfter(limite)) {
            return resultat(date, jour, h, TypePointage.ENTREE, heure, StatutHoraire.EN_RETARD, ecart,
                    "Arrivé avec " + ecart + " min de retard (début " + debut + ")" + contexte);
        }
        return resultat(date, jour, h, TypePointage.ENTREE, heure, StatutHoraire.ARRIVEE_REFUSEE, ecart,
                "Arrivée refusée : l'heure limite d'arrivée est " + limite + contexte);
    }

    private EvaluationHoraire evaluerDepart(LocalDate date, JourSemaine jour, HoraireJour h, LocalTime heure,
                                            String contexte) {
        LocalTime fin = h.getHeureFin();
        if (heure.isBefore(fin)) {
            long anticipe = minutes(heure, fin);
            return resultat(date, jour, h, TypePointage.SORTIE, heure, StatutHoraire.DEPART_ANTICIPE, anticipe,
                    "Parti " + anticipe + " min avant l'heure de fin (" + fin + ")" + contexte);
        }
        long apres = minutes(fin, heure);
        String detail = apres == 0 ? "Parti à l'heure" : "Parti " + apres + " min après l'heure de fin (" + fin + ")";
        return resultat(date, jour, h, TypePointage.SORTIE, heure, StatutHoraire.DEPART_A_L_HEURE, apres,
                detail + contexte);
    }

    private static long minutes(LocalTime de, LocalTime a) {
        return Duration.between(de, a).toMinutes();
    }

    private static EvaluationHoraire resultat(LocalDate date, JourSemaine jour, HoraireJour h, TypePointage type,
                                              LocalTime heure, StatutHoraire statut, long minutes, String explication) {
        return new EvaluationHoraire(date, jour, h.getTypeJour(), type, heure, statut, minutes, explication);
    }
}
