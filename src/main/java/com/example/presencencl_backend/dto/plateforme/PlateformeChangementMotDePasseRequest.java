package com.example.presencencl_backend.dto.plateforme;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * @param actuel  mot de passe actuel
 * @param nouveau nouveau mot de passe (16 caracteres minimum, 72 octets maximum)
 */
public record PlateformeChangementMotDePasseRequest(
        @NotBlank(message = "Le mot de passe actuel est obligatoire")
        @Size(max = 72, message = "Mot de passe trop long")
        String actuel,

        @NotBlank(message = "Le nouveau mot de passe est obligatoire")
        @Size(min = 16, max = 72, message = "Le mot de passe doit contenir entre 16 et 72 caractères")
        String nouveau
) {
}
