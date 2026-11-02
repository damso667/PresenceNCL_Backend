package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.entity.JournalAudit;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/**
 * Trace les evenements sensibles (connexions, echecs, changements de mot de passe, actions admin...).
 * Chaque ligne porte l'entreprise concernee (null si aucune n'est connue).
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final JournalAuditRepository journalAuditRepository;

    /** Evenement de l'entreprise courante (aucune entreprise si le contexte est ferme ou en mode racine). */
    public void enregistrer(ActionAudit action, UUID acteurId, UUID cibleId, String details) {
        enregistrerPour(ContexteEntreprise.courante(), action, acteurId, cibleId, details);
    }

    /**
     * Evenement d'une entreprise donnee : pour l'authentification, executee en mode racine, ou l'entreprise est
     * celle de l'utilisateur concerne. Une valeur reservee (FERME / RACINE) est enregistree comme « aucune ».
     */
    public void enregistrerPour(UUID entrepriseId, ActionAudit action, UUID acteurId, UUID cibleId, String details) {
        JournalAudit entree = new JournalAudit();
        entree.setEntrepriseId(ContexteEntreprise.estEntrepriseReelle(entrepriseId) ? entrepriseId : null);
        entree.setAction(action);
        entree.setActeurId(acteurId);
        entree.setCibleId(cibleId);
        entree.setAdresseIp(adresseIpCourante());
        entree.setDetails(details);
        journalAuditRepository.save(entree);
    }

    private static String adresseIpCourante() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributs) {
            return attributs.getRequest().getRemoteAddr();
        }
        return null;
    }
}
