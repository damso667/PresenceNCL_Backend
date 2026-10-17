package com.example.presencencl_backend.dto.employe;

import jakarta.validation.constraints.Size;

/**
 * @param motif raison de la desactivation (depart, suspension...), optionnel
 */
public record DesactivationRequest(
        @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères")
        String motif
) {
}
