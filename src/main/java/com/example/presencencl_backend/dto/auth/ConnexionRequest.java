package com.example.presencencl_backend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * @param identifiant    email ou matricule
 * @param motDePasse     mot de passe
 * @param appareilId     identifiant unique du telephone (obligatoire pour un employe, absent pour l'espace admin web)
 * @param codeEntreprise code de l'entreprise (ex : NCL), facultatif tant que APP_CODE_ENTREPRISE_OBLIGATOIRE=false ;
 *                       espaces autour toleres, casse indifferente, vide = absent
 */
public record ConnexionRequest(
        @NotBlank(message = "L'identifiant est obligatoire")
        @Size(max = 255, message = "Identifiant trop long")
        String identifiant,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(max = 72, message = "Mot de passe trop long")
        String motDePasse,

        @Size(max = 200, message = "Identifiant d'appareil trop long")
        String appareilId,

        @Size(max = 30, message = "Code entreprise trop long")
        @Pattern(regexp = "^\\s*[A-Za-z0-9-]*\\s*$",
                message = "Le code entreprise ne contient que des lettres, des chiffres et des tirets")
        String codeEntreprise
) {

    /** Code entreprise sans espaces, en majuscules ; null s'il est absent ou vide. */
    public String codeEntrepriseNormalise() {
        return codeEntreprise == null || codeEntreprise.isBlank()
                ? null
                : codeEntreprise.trim().toUpperCase(Locale.ROOT);
    }
}
