package com.example.presencencl_backend.dto.plateforme;

/**
 * Session de la console plateforme (pas de refresh token : reconnexion a l'expiration).
 *
 * @param jetonAcces JWT a envoyer dans l'en-tete "Authorization: Bearer ..." sur /api/plateforme/**
 * @param expireDans duree de validite du jeton, en secondes
 * @param compte     compte connecte
 */
public record PlateformeAuthResponse(String jetonAcces, long expireDans, ComptePlateformeResponse compte) {
}
