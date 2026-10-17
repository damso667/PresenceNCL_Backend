package com.example.presencencl_backend.dto.employe;

import com.example.presencencl_backend.enumerate.ActionAudit;

import java.time.Instant;
import java.util.UUID;

/**
 * Entree de l'historique d'un compte.
 *
 * @param acteur nom de la personne qui a fait l'action ("Système" si aucune, ex : echec de connexion)
 */
public record JournalAuditResponse(
        Long id,
        Instant horodatage,
        ActionAudit action,
        UUID acteurId,
        String acteur,
        String adresseIp,
        String details
) {
}
