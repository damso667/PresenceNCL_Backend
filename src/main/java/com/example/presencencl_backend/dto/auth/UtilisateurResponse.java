package com.example.presencencl_backend.dto.auth;

import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.entity.Utilisateur;

import java.time.Instant;
import java.util.UUID;

/**
 * Vue publique d'un utilisateur : jamais de mot de passe, ni d'identifiant d'appareil.
 */
public record UtilisateurResponse(
        UUID id,
        String matricule,
        String nom,
        String prenom,
        String email,
        Role role,
        boolean actif,
        boolean appareilLie,
        boolean verrouille,
        Instant derniereConnexion
) {

    public static UtilisateurResponse depuis(Utilisateur u) {
        return new UtilisateurResponse(
                u.getId(),
                u.getMatricule(),
                u.getNom(),
                u.getPrenom(),
                u.getEmail(),
                u.getRole(),
                u.isActif(),
                u.getAppareilId() != null,
                u.estVerrouille(Instant.now()),
                u.getDerniereConnexion()
        );
    }
}
