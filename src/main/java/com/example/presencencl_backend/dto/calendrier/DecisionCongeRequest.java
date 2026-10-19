package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.enumerate.StatutPeriodeAbsence;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Composant du backend PresenceNCL chargé de DecisionCongeRequest.
 */

public record DecisionCongeRequest(
        @NotNull StatutPeriodeAbsence decision,
        @Size(max = 500) String commentaire
) {
}

