package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.Pointage;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
