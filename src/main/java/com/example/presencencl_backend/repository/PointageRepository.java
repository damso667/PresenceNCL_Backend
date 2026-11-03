package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.Pointage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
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
}
