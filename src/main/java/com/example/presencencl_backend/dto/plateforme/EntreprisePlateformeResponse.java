package com.example.presencencl_backend.dto.plateforme;

import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Vue d'une entreprise dans la console plateforme : uniquement des compteurs, jamais le nom ou l'email d'un employe.
 *
 * @param pays               code pays ISO alpha-2 (CM si non renseigne)
 * @param utilisateursActifs nombre de comptes actifs par role (ADMIN, EMPLOYE, BORNE)
 * @param derniereActivite   dernier pointage ou derniere connexion d'un compte de l'entreprise (null si aucun)
 * @param pointagesMois      pointages du mois en cours (dans le fuseau de l'entreprise)
 */
public record EntreprisePlateformeResponse(
        UUID id,
        String code,
        String nom,
        String fuseauHoraire,
        String pays,
        StatutEntreprise statut,
        Instant creeLe,
        Map<Role, Long> utilisateursActifs,
        Instant derniereActivite,
        long pointagesMois
) {
}
