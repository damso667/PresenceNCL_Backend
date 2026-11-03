package com.example.presencencl_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Limitation des echecs de connexion (prefixe "app.limitation-connexion"), voir LimiteurConnexion.
 *
 * @param active                    false : aucune limitation (APP_LIMITATION_CONNEXION, defaut true)
 * @param maxEchecsParIp            echecs toleres par adresse IP sur une fenetre
 * @param maxEchecsParIdentifiant   echecs toleres par couple (code entreprise, identifiant) sur une fenetre
 * @param fenetre                   duree d'une fenetre fixe de comptage
 * @param maxEntrees                nombre maximal de compteurs gardes en memoire
 */
@ConfigurationProperties(prefix = "app.limitation-connexion")
public record LimitationConnexionProperties(
        boolean active,
        int maxEchecsParIp,
        int maxEchecsParIdentifiant,
        Duration fenetre,
        int maxEntrees
) {
}
