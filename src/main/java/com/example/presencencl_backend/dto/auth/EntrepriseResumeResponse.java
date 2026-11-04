package com.example.presencencl_backend.dto.auth;

import com.example.presencencl_backend.entity.Entreprise;

/**
 * Entreprise de l'utilisateur connecte, affichee par l'application (jamais son identifiant interne ni son statut).
 *
 * @param code          code saisi a la connexion (ex : NCL)
 * @param nom           nom affiche
 * @param fuseauHoraire fuseau IANA dans lequel s'interpretent les heures de pointage (ex : Africa/Douala)
 * @param pays          code pays ISO alpha-2 (CM si non renseigne)
 */
public record EntrepriseResumeResponse(String code, String nom, String fuseauHoraire, String pays) {

    public static EntrepriseResumeResponse depuis(Entreprise entreprise) {
        return new EntrepriseResumeResponse(entreprise.getCode(), entreprise.getNom(),
                entreprise.getFuseauHoraire(), entreprise.paysOuDefaut());
    }
}
