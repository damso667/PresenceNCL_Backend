package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.JournalAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par JournalAuditRepository.
 * <p>
 * JournalAudit n'est pas filtré par Hibernate ({@code @TenantId}) : chaque méthode déclarée ici filtre
 * explicitement l'entreprise (règle vérifiée par ArchitectureMultiEntrepriseTest).
 */

public interface JournalAuditRepository extends JpaRepository<JournalAudit, Long> {

    /** Historique des evenements concernant un utilisateur, limite a une entreprise. */
    Page<JournalAudit> findByEntrepriseIdAndCibleId(UUID entrepriseId, UUID cibleId, Pageable pageable);

    /**
     * Rattache a l'entreprise donnee les lignes ecrites sans entreprise (avant le module 2).
     * A n'appeler que lorsqu'il n'existe qu'une seule entreprise (InitialisationEntreprise).
     */
    @Modifying
    @Query("update JournalAudit j set j.entrepriseId = :entrepriseId where j.entrepriseId is null")
    int rattacherLignesSansEntreprise(@Param("entrepriseId") UUID entrepriseId);
}
