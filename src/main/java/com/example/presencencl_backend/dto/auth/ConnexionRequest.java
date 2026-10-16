package com.example.presencencl_backend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * @param identifiant email ou matricule
 * @param motDePasse  mot de passe
 * @param appareilId  identifiant unique du telephone (obligatoire pour un employe, absent pour l'espace admin web)
 */
public record ConnexionRequest(
        @NotBlank(message = "L'identifiant est obligatoire")
        @Size(max = 255, message = "Identifiant trop long")
        String identifiant,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(max = 72, message = "Mot de passe trop long")
        String motDePasse,

        @Size(max = 200, message = "Identifiant d'appareil trop long")
        String appareilId
) {
}
