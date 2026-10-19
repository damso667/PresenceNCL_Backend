package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.enumerate.PeriodeJournee;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Composant du backend PresenceNCL chargé de AbsenceJustifieeRequest.
 */

public record AbsenceJustifieeRequest(
        @NotNull UUID utilisateurId,
        @NotNull LocalDate dateDebut,
        @NotNull LocalDate dateFin,
        @NotNull PeriodeJournee periodeJournee,
        @NotBlank @Size(max = 120) String motif,
        @Size(max = 500) String commentaire
) {
}
