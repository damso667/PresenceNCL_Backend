package com.example.presencencl_backend.dto.plateforme;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * Connexion a la console du proprietaire de la plateforme.
 *
 * @param email      email du compte plateforme (casse indifferente)
 * @param motDePasse mot de passe
 */
public record PlateformeConnexionRequest(
        @NotBlank(message = "L'email est obligatoire")
        @Size(max = 255, message = "Email trop long")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(max = 72, message = "Mot de passe trop long")
        String motDePasse
) {

    /** Email sans espaces, en minuscules. */
    public String emailNormalise() {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
