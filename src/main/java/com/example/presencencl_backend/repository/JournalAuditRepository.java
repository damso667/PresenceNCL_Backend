package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.JournalAudit;
import com.example.presencencl_backend.enumerate.ActionAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par JournalAuditRepository.
 * <p>
 * JournalAudit n'est pas filtré par Hibernate ({@code @TenantId}) : chaque méthode déclarée ici filtre
 * explicitement l'entreprise (règle vérifiée par ArchitectureMultiEntrepriseTest), sauf les trois méthodes de
 * purge (rétention), globales par nature et réservées à RetentionJournalAudit (liste blanche du même test).
 */

public interface JournalAuditRepository extends JpaRepository<JournalAudit, Long> {

    /** Historique des evenements concernant un utilisateur, limite a une entreprise. */
    Page<JournalAudit> findByEntrepriseIdAndCibleId(UUID entrepriseId, UUID cibleId, Pageable pageable);

    /**
     * Journal de l'entreprise (vue admin) : une entreprise, des actions donnees, horodatage dans [debut, fin[.
     * Les lignes sans entreprise (console plateforme, code entreprise inconnu) n'y figurent jamais.
     */
    Page<JournalAudit> findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
            UUID entrepriseId, Collection<ActionAudit> actions, Instant debut, Instant fin, Pageable pageable);

    /**
     * Journal de la console plateforme : evenements SANS entreprise, limites aux actions de la plateforme
     * (les echecs de connexion « code entreprise inconnu », eux aussi sans entreprise, en sont exclus).
     */
    Page<JournalAudit> findByEntrepriseIdIsNullAndActionIn(Collection<ActionAudit> actions, Pageable pageable);

    // ------------------------------------------------------------------ retention (purge GLOBALE, par lots)

    /** Purge : identifiants des lignes anterieures au seuil, toutes entreprises confondues (un lot, par id croissant). */
    @Query("select j.id from JournalAudit j where j.horodatage < :seuil order by j.id")
    List<Long> idsPurgeAnterieursA(@Param("seuil") Instant seuil, Pageable lot);

    /** Purge : identifiants des lignes d'une action anterieures au seuil, toutes entreprises confondues (un lot). */
    @Query("select j.id from JournalAudit j where j.action = :action and j.horodatage < :seuil order by j.id")
    List<Long> idsPurgeActionAnterieursA(@Param("action") ActionAudit action, @Param("seuil") Instant seuil,
                                         Pageable lot);

    /** Purge : supprime un lot de lignes, dans sa propre transaction courte (la table n'est jamais verrouillee longtemps). */
    @Transactional
    @Modifying
    @Query("delete from JournalAudit j where j.id in :ids")
    int supprimerPurgeParIds(@Param("ids") Collection<Long> ids);
}
