package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.rapport.RapportPresenceData;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.StatutPresenceJournee;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.enumerate.CodeErreur;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service @RequiredArgsConstructor
/**
 * Service métier responsable de RapportPresenceService dans le traitement des présences.
 */
public class RapportPresenceService {
    private final PresenceService presenceService;
    private final EntrepriseService entrepriseService;

    @Transactional(readOnly=true)
    public RapportPresenceData preparer(LocalDate debut, LocalDate fin, java.util.UUID utilisateurId,
                                        StatutPresenceJournee statut) {
        if (debut == null || fin == null || debut.isAfter(fin))
            throw new ApiException(CodeErreur.PERIODE_INVALIDE, "Renseignez une période valide");
        List<PresenceJourResponse> lignes = presenceService.rapportPourAdmin(debut, fin, utilisateurId, statut).stream()
                .filter(l -> l.statut() != StatutPresenceJournee.REPOS
                        && l.statut() != StatutPresenceJournee.NON_CONVOQUE
                        && l.statut() != StatutPresenceJournee.AVANT_EMBAUCHE
                        && l.statut() != StatutPresenceJournee.COMPTE_DESACTIVE)
                .toList();
        int attendues = (int) lignes.stream().filter(PresenceJourResponse::jourOuvre).count();
        int presentes = (int) lignes.stream().filter(l -> l.heureEntree() != null).count();
        int absentes = (int) lignes.stream().filter(l -> l.statut() == StatutPresenceJournee.ABSENT
                || l.statut() == StatutPresenceJournee.ABSENCE_PARTIELLE).count();
        int retards = (int) lignes.stream().filter(RapportPresenceService::estEnRetard).count();
        int incomplets = (int) lignes.stream().filter(l -> l.statut() == StatutPresenceJournee.POINTAGE_INCOMPLET).count();
        int conges = (int) lignes.stream().filter(l -> l.natureAbsence() == com.example.presencencl_backend.enumerate.NatureAbsence.CONGE).count();
        int employes = (int) lignes.stream().map(PresenceJourResponse::utilisateurId).distinct().count();
        double taux = attendues == 0 ? 0.0 : Math.round((double) presentes / attendues * 1000.0) / 10.0;
        var parametres = entrepriseService.courante();
        return new RapportPresenceData(parametres.getNom() == null || parametres.getNom().isBlank()
                ? "PresenceNCL" : parametres.getNom(), parametres.getFuseauHoraire(), debut, fin,
                Instant.now(), employes, attendues, taux, presentes, absentes, retards, incomplets, conges, lignes);
    }

    private static boolean estEnRetard(PresenceJourResponse ligne) {
        return ligne.evenements().stream().anyMatch(e -> e.type() == com.example.presencencl_backend.enumerate.TypePointage.ENTREE
                && e.statutHoraire() == StatutHoraire.EN_RETARD);
    }
}
