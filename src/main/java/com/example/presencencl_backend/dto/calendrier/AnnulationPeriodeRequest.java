package com.example.presencencl_backend.dto.calendrier;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Composant du backend PresenceNCL chargé de AnnulationPeriodeRequest.
 */

public record AnnulationPeriodeRequest(
        @NotBlank(message = "Le motif de l'annulation est obligatoire")
        @Size(max = 500, message = "Le motif ne doit pas dépasser 500 caractères")
        String motif
) {
}
