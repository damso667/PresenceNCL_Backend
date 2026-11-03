package com.example.presencencl_backend.dto.auth;

import java.time.Instant;

/**
 * @param accessToken           JWT a envoyer dans l'en-tete "Authorization: Bearer ..."
 * @param typeJeton             toujours "Bearer"
 * @param expireDans            duree de validite de l'access token, en secondes
 * @param refreshToken          jeton (usage unique) pour obtenir une nouvelle paire de jetons
 * @param refreshExpireLe       date d'expiration du refresh token
 * @param doitChangerMotDePasse si true, seul le changement de mot de passe est autorise
 * @param entreprise            entreprise de l'utilisateur (code et nom)
 */
public record AuthResponse(
        String accessToken,
        String typeJeton,
        long expireDans,
        String refreshToken,
        Instant refreshExpireLe,
        boolean doitChangerMotDePasse,
        UtilisateurResponse utilisateur,
        EntrepriseResumeResponse entreprise
) {
}
