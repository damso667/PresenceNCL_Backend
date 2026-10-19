package com.example.presencencl_backend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Composant du backend PresenceNCL chargé de DeconnexionRequest.
 */

public record DeconnexionRequest(
        @NotBlank(message = "Le refresh token est obligatoire")
        @Size(max = 200, message = "Refresh token invalide")
        String refreshToken
) {
}
