package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.JourFerie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par JourFerieRepository.
 */

public interface JourFerieRepository extends JpaRepository<JourFerie, UUID> {

    List<JourFerie> findByActifTrueAndDateBetweenOrderByDateAsc(LocalDate debut, LocalDate fin);

    List<JourFerie> findByDateBetweenOrderByDateAsc(LocalDate debut, LocalDate fin);

    boolean existsByDateAndIdNot(LocalDate date, UUID id);

    Optional<JourFerie> findByDate(LocalDate date);
    Optional<JourFerie> findByDateAndActifTrue(LocalDate date);

    /** Un jour officiel deja genere pour cette annee (meme deplace ou desactive par l'admin). */
    boolean existsByCodeAndAnnee(String code, Integer annee);

    /** Lignes creees avant l'ajout de la colonne origine : ce sont des saisies de l'admin. */
    @Modifying
    @Query("update JourFerie j set j.origine = com.example.presencencl_backend.enumerate.OrigineJourFerie.ENTREPRISE "
            + "where j.origine is null")
    int completerOrigineManquante();
}
