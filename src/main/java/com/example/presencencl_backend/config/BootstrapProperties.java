package com.example.presencencl_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Premier administrateur cree au demarrage (prefixe "app.bootstrap").
 */
@ConfigurationProperties(prefix = "app.bootstrap")
public record BootstrapProperties(
        String adminEmail,
        String adminMotDePasse,
        String borneEmail,
        String borneMotDePasse
) {
}
