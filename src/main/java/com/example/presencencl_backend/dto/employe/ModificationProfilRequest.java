package com.example.presencencl_backend.dto.employe;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Ce qu'un employe peut modifier lui-meme. Email, nom, role, matricule restent geres par l'admin.
 */
public record ModificationProfilRequest(
        @Size(max = 30, message = "Numéro de téléphone trop long")
        @Pattern(regexp = FormatsValidation.TELEPHONE, message = FormatsValidation.MESSAGE_TELEPHONE)
        String telephone
) {
}
