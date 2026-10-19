package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.JournalAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par JournalAuditRepository.
 */

public interface JournalAuditRepository extends JpaRepository<JournalAudit, Long> {

    /** Historique des evenements concernant un utilisateur. */
    Page<JournalAudit> findByCibleId(UUID cibleId, Pageable pageable);
}
