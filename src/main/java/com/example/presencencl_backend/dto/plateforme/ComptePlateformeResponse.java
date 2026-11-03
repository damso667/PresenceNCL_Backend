package com.example.presencencl_backend.dto.plateforme;

import com.example.presencencl_backend.entity.ComptePlateforme;

import java.util.UUID;

/**
 * Compte du proprietaire de la plateforme (jamais le hash du mot de passe ni l'etat de verrouillage).
 */
public record ComptePlateformeResponse(UUID id, String email) {

    public static ComptePlateformeResponse depuis(ComptePlateforme compte) {
        return new ComptePlateformeResponse(compte.getId(), compte.getEmail());
    }
}
