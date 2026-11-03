package com.example.presencencl_backend.dto.plateforme;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * @param motif raison de la suspension (enregistree dans le journal de la plateforme)
 */
public record SuspensionEntrepriseRequest(
        @NotBlank(message = "Le motif est obligatoire")
        @Size(max = 500, message = "Le motif ne doit pas dépasser 500 caractères")
        String motif
) {
}
