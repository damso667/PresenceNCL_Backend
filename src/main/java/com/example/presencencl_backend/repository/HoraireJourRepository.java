package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.enumerate.JourSemaine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par HoraireJourRepository
 * (filtrées sur l'entreprise courante : un horaire par jour et par entreprise).
 */

public interface HoraireJourRepository extends JpaRepository<HoraireJour, UUID> {

    Optional<HoraireJour> findByJour(JourSemaine jour);

    boolean existsByJour(JourSemaine jour);
}
