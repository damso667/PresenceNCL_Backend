package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.enumerate.PeriodeJournee;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Composant du backend PresenceNCL chargé de CreationCongeAdminRequest.
 */

public record CreationCongeAdminRequest(
        @NotNull UUID utilisateurId,
        @NotNull LocalDate dateDebut,
        @NotNull LocalDate dateFin,
        @NotNull PeriodeJournee periodeJournee,
        @Size(max = 120) String motif,
        @Size(max = 500) String commentaire
) {
}
