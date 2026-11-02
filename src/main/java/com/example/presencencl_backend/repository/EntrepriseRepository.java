package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.Entreprise;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux entreprises clientes (table non filtrée par entreprise).
 */
public interface EntrepriseRepository extends JpaRepository<Entreprise, UUID> {

    Optional<Entreprise> findByCode(String code);
}
