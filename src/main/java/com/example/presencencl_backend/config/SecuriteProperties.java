package com.example.presencencl_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Parametres de securite (prefixe "app.securite" dans application.properties).
 */
@ConfigurationProperties(prefix = "app.securite")
public record SecuriteProperties(
        String jwtSecret,
        String jwtEmetteur,
        Duration dureeAccessToken,
        Duration dureeRefreshTokenMobile,
        Duration dureeRefreshTokenWeb,
        int maxTentativesEchouees,
        Duration dureeVerrouillage,
        List<String> corsOriginesAutorisees,
        /** true : la connexion exige le code entreprise (APP_CODE_ENTREPRISE_OBLIGATOIRE, defaut false). */
        boolean codeEntrepriseObligatoire
) {
}
