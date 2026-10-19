package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.rapport.TableauBordResponse;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.StatutPresenceJournee;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;

@Service @RequiredArgsConstructor
/**
 * Service métier responsable de TableauBordService dans le traitement des présences.
 */
public class TableauBordService {
    private final PresenceService presenceService;
    private final ParametresService parametresService;

    @Transactional(readOnly=true)
    public TableauBordResponse consulter(LocalDate date) {
        LocalDate jour = date == null ? parametresService.maintenant().toLocalDate() : date;
        List<PresenceJourResponse> lignes = presenceService.calculerPourAdmin(jour, null);
        int attendus = (int) lignes.stream().filter(PresenceJourResponse::jourOuvre).count();
        int presents = (int) lignes.stream().filter(l -> l.jourOuvre() && l.heureEntree() != null).count();
        int absents = compter(lignes, StatutPresenceJournee.ABSENT, StatutPresenceJournee.ABSENCE_PARTIELLE);
        int retards = (int) lignes.stream().filter(l -> l.evenements().stream().anyMatch(e ->
                e.type() == com.example.presencencl_backend.enumerate.TypePointage.ENTREE
                        && e.statutHoraire() == StatutHoraire.EN_RETARD)).count();
        int incomplets = compter(lignes, StatutPresenceJournee.POINTAGE_INCOMPLET);
        int conges = (int) lignes.stream().filter(l -> l.natureAbsence() == com.example.presencencl_backend.enumerate.NatureAbsence.CONGE).count();
        int justifiees = (int) lignes.stream().filter(l -> l.natureAbsence() == com.example.presencencl_backend.enumerate.NatureAbsence.ABSENCE_JUSTIFIEE).count();
        int ferie = compter(lignes, StatutPresenceJournee.JOUR_FERIE);
        int repos = compter(lignes, StatutPresenceJournee.REPOS);
        int nonConvoques = compter(lignes, StatutPresenceJournee.NON_CONVOQUE);
        List<PresenceJourResponse> alertes = lignes.stream().filter(l -> l.aVerifier()
                || l.statut() == StatutPresenceJournee.ABSENT
                || l.statut() == StatutPresenceJournee.ABSENCE_PARTIELLE
                || l.evenements().stream().anyMatch(e -> e.statutHoraire() == StatutHoraire.EN_RETARD)).toList();
        double taux = attendus == 0 ? 0.0 : Math.round((double) presents / attendus * 1000.0) / 10.0;
        return new TableauBordResponse(jour, parametresService.fuseau().getId(), lignes.size(), attendus,
                presents, absents, retards, incomplets, conges, justifiees, ferie, repos, nonConvoques, taux, alertes);
    }

    private static int compter(List<PresenceJourResponse> lignes, StatutPresenceJournee... statuts) {
        return (int) lignes.stream().filter(l -> java.util.Arrays.asList(statuts).contains(l.statut())).count();
    }
}
