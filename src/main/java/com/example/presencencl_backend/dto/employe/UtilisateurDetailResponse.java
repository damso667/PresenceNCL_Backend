package com.example.presencencl_backend.dto.employe;

import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Fiche complete d'un employe, reservee a l'admin. Jamais de mot de passe ni d'identifiant d'appareil.
 */
public record UtilisateurDetailResponse(
        UUID id,
        String matricule,
        String nom,
        String prenom,
        String email,
        String telephone,
        String poste,
        String departement,
        LocalDate dateEmbauche,
        Role role,
        boolean actif,
        Instant desactiveLe,
        String motifDesactivation,
        boolean doitChangerMotDePasse,
        boolean appareilLie,
        Instant appareilLieLe,
        boolean verrouille,
        Instant verrouilleJusquA,
        int tentativesEchouees,
        Instant derniereConnexion,
        Instant creeLe,
        Instant modifieLe
) {

    public static UtilisateurDetailResponse depuis(Utilisateur u) {
        boolean verrouille = u.estVerrouille(Instant.now());
        return new UtilisateurDetailResponse(
                u.getId(),
                u.getMatricule(),
                u.getNom(),
                u.getPrenom(),
                u.getEmail(),
                u.getTelephone(),
                u.getPoste(),
                u.getDepartement(),
                u.getDateEmbauche(),
                u.getRole(),
                u.isActif(),
                u.getDesactiveLe(),
                u.getMotifDesactivation(),
                u.isDoitChangerMdp(),
                u.getAppareilId() != null,
                u.getAppareilLieLe(),
                verrouille,
                verrouille ? u.getVerrouilleJusquA() : null,
                u.getTentativesEchouees(),
                u.getDerniereConnexion(),
                u.getCreeLe(),
                u.getModifieLe()
        );
    }
}
