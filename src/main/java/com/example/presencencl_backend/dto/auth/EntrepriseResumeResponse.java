package com.example.presencencl_backend.dto.auth;

import com.example.presencencl_backend.entity.Entreprise;

/**
 * Entreprise de l'utilisateur connecte, affichee par l'application (jamais son identifiant interne ni son statut).
 *
 * @param code code saisi a la connexion (ex : NCL)
 * @param nom  nom affiche
 */
public record EntrepriseResumeResponse(String code, String nom) {

    public static EntrepriseResumeResponse depuis(Entreprise entreprise) {
        return new EntrepriseResumeResponse(entreprise.getCode(), entreprise.getNom());
    }
}
