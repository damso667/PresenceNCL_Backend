package com.example.presencencl_backend.dto.journal;

import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CategorieJournal;

import java.time.Instant;

/**
 * Entree du journal de l'entreprise (vue admin, GET /api/admin/journal).
 *
 * @param acteur    nom affiche de la personne qui a fait l'action ("Système" si aucune, "Borne" pour une borne)
 * @param cible     nom affiche du compte vise ("Borne" pour une borne) ; null si l'evenement ne vise pas un compte
 * @param adresseIp adresse IP de la requete d'origine (null pour une tache automatique)
 */
public record JournalEntrepriseResponse(
        Long id,
        Instant horodatage,
        ActionAudit action,
        CategorieJournal categorie,
        String acteur,
        String cible,
        String adresseIp,
        String details
) {
}
