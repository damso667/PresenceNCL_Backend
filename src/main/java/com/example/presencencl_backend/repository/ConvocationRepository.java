package com.example.presencencl_backend.repository;
import com.example.presencencl_backend.entity.Convocation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
public interface ConvocationRepository extends JpaRepository<Convocation, UUID> {
    boolean existsByUtilisateurIdAndDateTravailAndActiveTrue(UUID utilisateurId, LocalDate dateTravail);
    List<Convocation> findByDateTravailOrderByUtilisateurNomAsc(LocalDate dateTravail);
}
