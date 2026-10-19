package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.JourFerie;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JourFerieRepository extends JpaRepository<JourFerie, UUID> {

    List<JourFerie> findByActifTrueAndDateBetweenOrderByDateAsc(LocalDate debut, LocalDate fin);

    List<JourFerie> findByDateBetweenOrderByDateAsc(LocalDate debut, LocalDate fin);

    boolean existsByDateAndIdNot(LocalDate date, UUID id);

    Optional<JourFerie> findByDate(LocalDate date);
    Optional<JourFerie> findByDateAndActifTrue(LocalDate date);
}
