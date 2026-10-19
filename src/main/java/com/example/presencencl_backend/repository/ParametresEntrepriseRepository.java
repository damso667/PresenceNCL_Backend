package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.ParametresEntreprise;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Dépôt Spring Data donnant accès aux données persistées par ParametresEntrepriseRepository.
 */

public interface ParametresEntrepriseRepository extends JpaRepository<ParametresEntreprise, Short> {
}
