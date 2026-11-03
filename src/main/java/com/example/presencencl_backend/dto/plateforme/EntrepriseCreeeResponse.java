package com.example.presencencl_backend.dto.plateforme;

import java.util.UUID;

/**
 * Resultat de la creation d'une entreprise. Les mots de passe generes ne sont affiches qu'UNE fois, ici :
 * ils ne sont ni journalises ni recuperables ensuite.
 */
public record EntrepriseCreeeResponse(EntreprisePlateformeResponse entreprise, CompteAdmin admin, CompteBorne borne) {

    /** Admin initial : mot de passe temporaire a changer a la premiere connexion. */
    public record CompteAdmin(UUID id, String email, String motDePasseTemporaire) {
    }

    /** Compte de la tablette qui affiche le QR. */
    public record CompteBorne(UUID id, String email, String motDePasse) {
    }
}
