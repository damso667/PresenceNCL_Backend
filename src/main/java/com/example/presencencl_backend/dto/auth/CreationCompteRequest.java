package com.example.presencencl_backend.dto.auth;

import com.example.presencencl_backend.dto.employe.FormatsValidation;
import com.example.presencencl_backend.enumerate.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Creation d'un compte par l'administrateur. Le mot de passe temporaire est genere par le serveur.
 * Matricule, telephone, poste, departement et date d'embauche sont optionnels.
 */
public record CreationCompteRequest(
        @Size(max = 30, message = "Le matricule ne doit pas dépasser 30 caractères")
        @Pattern(regexp = FormatsValidation.MATRICULE, message = FormatsValidation.MESSAGE_MATRICULE)
        String matricule,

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

        @NotNull(message = "Le rôle est obligatoire (EMPLOYE ou ADMIN)")
        Role role,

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
