package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.enumerate.JourSemaine;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Dépôt Spring Data donnant accès aux données persistées par HoraireJourRepository.
 */

public interface HoraireJourRepository extends JpaRepository<HoraireJour, JourSemaine> {
}
