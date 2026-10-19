package com.example.presencencl_backend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Composant du backend PresenceNCL chargé de ChangementMotDePasseRequest.
 */

public record ChangementMotDePasseRequest(
        @NotBlank(message = "Le mot de passe actuel est obligatoire")
        @Size(max = 72, message = "Mot de passe trop long")
        String ancienMotDePasse,

        @NotBlank(message = "Le nouveau mot de passe est obligatoire")
        @Size(min = 10, max = 72, message = "Le mot de passe doit contenir entre 10 et 72 caractères")
        String nouveauMotDePasse
) {
}
