package com.example.presencencl_backend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * @param refreshToken jeton recu a la connexion
 * @param appareilId   doit etre le meme que celui utilise a la connexion
 */
public record RafraichirRequest(
        @NotBlank(message = "Le refresh token est obligatoire")
        @Size(max = 200, message = "Refresh token invalide")
        String refreshToken,

        @Size(max = 200, message = "Identifiant d'appareil trop long")
        String appareilId
) {
}
