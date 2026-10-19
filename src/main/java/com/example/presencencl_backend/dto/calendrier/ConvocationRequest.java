package com.example.presencencl_backend.dto.calendrier;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
/**
 * Composant du backend PresenceNCL chargé de ConvocationRequest.
 */
public record ConvocationRequest(@NotNull UUID utilisateurId, @NotNull LocalDate dateTravail) {}
