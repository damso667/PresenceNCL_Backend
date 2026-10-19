package com.example.presencencl_backend.repository;
import com.example.presencencl_backend.entity.CorrectionPointage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
public interface CorrectionPointageRepository extends JpaRepository<CorrectionPointage, UUID> {
    java.util.Optional<CorrectionPointage> findByIdAndUtilisateurIdAndDateLocale(UUID id, UUID utilisateurId, LocalDate dateLocale);
    List<CorrectionPointage> findByUtilisateurIdAndDateLocaleOrderByCreeLeAsc(UUID utilisateurId, LocalDate dateLocale);
    List<CorrectionPointage> findByUtilisateurIdAndDateLocaleOrderByCreeLeDesc(UUID utilisateurId, LocalDate dateLocale);
}
