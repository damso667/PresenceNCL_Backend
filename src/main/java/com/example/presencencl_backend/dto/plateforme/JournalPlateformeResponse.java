package com.example.presencencl_backend.dto.plateforme;

import com.example.presencencl_backend.enumerate.ActionAudit;

import java.time.Instant;

/**
 * Ligne du journal de la console plateforme.
 *
 * @param entrepriseCode code de l'entreprise concernee (null pour les evenements du compte plateforme lui-meme
 *                       ou si l'entreprise a ete supprimee)
 */
public record JournalPlateformeResponse(
        Instant horodatage,
        ActionAudit action,
        String entrepriseCode,
        String details,
        String adresseIp
) {
}
