package com.example.presencencl_backend.dto.employe;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Modification complete d'un employe par l'admin (PUT) : envoyer TOUS les champs.
 * Un champ optionnel absent ou vide est efface.
 * Le role, le mot de passe et l'appareil se gerent avec leurs routes dediees.
 */
public record ModificationUtilisateurRequest(
        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne doit pas dépasser 100 caractères")
        String nom,

        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Le prénom ne doit pas dépasser 100 caractères")
        String prenom,

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "Email invalide")
        @Size(max = 255, message = "Email trop long")
        String email,

        @Size(max = 30, message = "Le matricule ne doit pas dépasser 30 caractères")
        @Pattern(regexp = FormatsValidation.MATRICULE, message = FormatsValidation.MESSAGE_MATRICULE)
        String matricule,

        @Size(max = 30, message = "Numéro de téléphone trop long")
        @Pattern(regexp = FormatsValidation.TELEPHONE, message = FormatsValidation.MESSAGE_TELEPHONE)
        String telephone,

        @Size(max = 100, message = "Le poste ne doit pas dépasser 100 caractères")
        String poste,

        @Size(max = 100, message = "Le département ne doit pas dépasser 100 caractères")
        String departement,

        LocalDate dateEmbauche
) {
}
