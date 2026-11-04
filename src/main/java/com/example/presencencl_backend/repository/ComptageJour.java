package com.example.presencencl_backend.repository;

import java.time.LocalDate;

/**
 * Projection d'une requete agregee par jour (console plateforme) : un jour et un nombre, sans donnee personnelle.
 */
public record ComptageJour(LocalDate date, Long nombre) {
}
