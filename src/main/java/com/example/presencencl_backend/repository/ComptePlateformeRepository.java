package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.ComptePlateforme;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data des comptes du propriétaire de la plateforme (table non filtrée par entreprise).
 */
public interface ComptePlateformeRepository extends JpaRepository<ComptePlateforme, UUID> {

    Optional<ComptePlateforme> findByEmailIgnoreCase(String email);
}
