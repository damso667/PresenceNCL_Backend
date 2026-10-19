package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.entity.PeriodeAbsence;
import com.example.presencencl_backend.enumerate.NatureAbsence;
import com.example.presencencl_backend.enumerate.OriginePeriodeAbsence;
import com.example.presencencl_backend.enumerate.PeriodeJournee;
import com.example.presencencl_backend.enumerate.StatutPeriodeAbsence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Composant du backend PresenceNCL chargé de PeriodeAbsenceResponse.
 */

public record PeriodeAbsenceResponse(
        UUID id,
        UUID utilisateurId,
        String nomEmploye,
        NatureAbsence nature,
        StatutPeriodeAbsence statut,
        PeriodeJournee periodeJournee,
        OriginePeriodeAbsence origine,
        LocalDate dateDebut,
        LocalDate dateFin,
        String motif,
        String commentaire,
        UUID decidePar,
        Instant decideLe,
        String commentaireDecision,
        Instant creeLe
) {
    public static PeriodeAbsenceResponse depuis(PeriodeAbsence periode) {
        String nom = periode.getUtilisateur().getPrenom() + " " + periode.getUtilisateur().getNom();
        return new PeriodeAbsenceResponse(periode.getId(), periode.getUtilisateur().getId(), nom,
                periode.getNature(), periode.getStatut(), periode.getPeriodeJournee(), periode.getOrigine(),
                periode.getDateDebut(), periode.getDateFin(), periode.getMotif(), periode.getCommentaire(),
                periode.getDecidePar(), periode.getDecideLe(), periode.getCommentaireDecision(), periode.getCreeLe());
    }
}

