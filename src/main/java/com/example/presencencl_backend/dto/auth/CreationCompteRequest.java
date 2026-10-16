package com.example.presencencl_backend.dto.auth;

import com.example.presencencl_backend.enumerate.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Creation d'un compte par l'administrateur. Le mot de passe temporaire est genere par le serveur.
 */
public record CreationCompteRequest(
        /* Optionnel : peut etre absent, null ou vide */
        @Size(max = 30, message = "Le matricule ne doit pas dépasser 30 caractères")
        @Pattern(regexp = "^\\s*[A-Za-z0-9_-]*\\s*$", message = "Le matricule ne doit contenir que lettres, chiffres, - ou _")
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
        Role role
) {
}
