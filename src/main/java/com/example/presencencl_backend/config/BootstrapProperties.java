package com.example.presencencl_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Locale;

/**
 * Premier administrateur cree au demarrage (prefixe "app.bootstrap").
 *
 * @param entrepriseCode code de l'entreprise historique creee au premier demarrage (APP_ENTREPRISE_CODE, defaut NCL)
 */
@ConfigurationProperties(prefix = "app.bootstrap")
public record BootstrapProperties(
        String adminEmail,
        String adminMotDePasse,
        String borneEmail,
        String borneMotDePasse,
        String entrepriseCode
) {

    public static final String CODE_ENTREPRISE_PAR_DEFAUT = "NCL";

    /** Code de l'entreprise historique, en majuscules ({@value #CODE_ENTREPRISE_PAR_DEFAUT} si absent). */
    public String codeEntreprise() {
        return entrepriseCode == null || entrepriseCode.isBlank()
                ? CODE_ENTREPRISE_PAR_DEFAUT
                : entrepriseCode.trim().toUpperCase(Locale.ROOT);
    }
}
