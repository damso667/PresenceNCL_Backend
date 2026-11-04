package com.example.presencencl_backend.dto.plateforme;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * Creation d'une entreprise cliente par le proprietaire de la plateforme.
 *
 * @param code          code saisi a la connexion (meme format que la connexion : lettres, chiffres, tirets),
 *                      enregistre en majuscules
 * @param nom           nom affiche
 * @param fuseauHoraire fuseau IANA (defaut Africa/Douala)
 * @param pays          code pays ISO 3166-1 alpha-2 (defaut CM) : choisit le calendrier des jours feries officiels
 * @param admin         premier administrateur de l'entreprise (mot de passe temporaire genere)
 * @param borneEmail    email du compte borne (defaut borne@presencencl.local)
 */
public record CreationEntrepriseRequest(
        @NotBlank(message = "Le code entreprise est obligatoire")
        @Size(max = 30, message = "Code entreprise trop long")
        @Pattern(regexp = "^\\s*[A-Za-z0-9-]+\\s*$",
                message = "Le code entreprise ne contient que des lettres, des chiffres et des tirets")
        String code,

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 150, message = "Le nom ne doit pas dépasser 150 caractères")
        String nom,

        @Size(max = 50, message = "Fuseau horaire trop long")
        String fuseauHoraire,

        @Size(max = 10, message = "Code pays trop long")
        String pays,

        @NotNull(message = "L'administrateur est obligatoire")
        @Valid
        AdminInitial admin,

        @Email(message = "Email de la borne invalide")
        @Size(max = 255, message = "Email de la borne trop long")
        String borneEmail
) {

    /** Premier administrateur de la nouvelle entreprise. */
    public record AdminInitial(
            @NotBlank(message = "Le nom est obligatoire")
            @Size(max = 100, message = "Le nom ne doit pas dépasser 100 caractères")
            String nom,

            @NotBlank(message = "Le prénom est obligatoire")
            @Size(max = 100, message = "Le prénom ne doit pas dépasser 100 caractères")
            String prenom,

            @NotBlank(message = "L'email est obligatoire")
            @Email(message = "Email invalide")
            @Size(max = 255, message = "Email trop long")
            String email
    ) {
    }

    /** Code sans espaces, en majuscules (comme a la connexion). */
    public String codeNormalise() {
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
