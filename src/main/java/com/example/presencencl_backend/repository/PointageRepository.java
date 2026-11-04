package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.Pointage;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.TypePointage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par PointageRepository.
 */

public interface PointageRepository extends JpaRepository<Pointage, UUID> {
    List<Pointage> findByUtilisateurIdAndDateLocaleOrderByHorodatageAsc(UUID utilisateurId, LocalDate dateLocale);
    Optional<Pointage> findByRequestId(UUID requestId);
    boolean existsByUtilisateurIdAndQrJti(UUID utilisateurId, String qrJti);
    Optional<Pointage> findByIdAndUtilisateurIdAndDateLocale(UUID id, UUID utilisateurId, LocalDate dateLocale);
    List<Pointage> findByDateLocaleBetweenOrderByDateLocaleAscHorodatageAsc(LocalDate debut, LocalDate fin);

    /** Console plateforme : nombre de pointages de l'entreprise courante sur une periode (filtre @TenantId). */
    long countByDateLocaleBetween(LocalDate debut, LocalDate fin);

    /** Console plateforme : dernier pointage de l'entreprise courante (filtre @TenantId). */
    @Query("select max(p.horodatage) from Pointage p")
    Optional<Instant> dernierHorodatage();

    /** Console plateforme : nombre de pointages par jour de l'entreprise courante (filtre @TenantId). */
    @Query("select new com.example.presencencl_backend.repository.ComptageJour(p.dateLocale, count(p)) "
            + "from Pointage p where p.dateLocale between :debut and :fin group by p.dateLocale")
    List<ComptageJour> compterParJour(@Param("debut") LocalDate debut, @Param("fin") LocalDate fin);

    /** Console plateforme : comptes distincts d'un role ayant un pointage du type donne, par jour (filtre @TenantId). */
    @Query("select new com.example.presencencl_backend.repository.ComptageJour(p.dateLocale, count(distinct p.utilisateur.id)) "
            + "from Pointage p where p.type = :type and p.utilisateur.role = :role "
            + "and p.dateLocale between :debut and :fin group by p.dateLocale")
    List<ComptageJour> compterComptesParJour(@Param("type") TypePointage type, @Param("role") Role role,
                                             @Param("debut") LocalDate debut, @Param("fin") LocalDate fin);
}
