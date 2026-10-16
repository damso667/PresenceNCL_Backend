package com.example.presencencl_backend.service;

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
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final JournalAuditRepository journalAuditRepository;

    public void enregistrer(ActionAudit action, UUID acteurId, UUID cibleId, String details) {
        JournalAudit entree = new JournalAudit();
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
