package com.example.presencencl_backend.dto.auth;

/**
 * Le mot de passe temporaire n'est affiche qu'une seule fois : il n'est stocke que sous forme hachee.
 */
public record CompteCreeResponse(
        UtilisateurResponse utilisateur,
        String motDePasseTemporaire
) {
}
