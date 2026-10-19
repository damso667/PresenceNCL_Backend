package com.example.presencencl_backend.dto.calendrier;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
public record ConvocationRequest(@NotNull UUID utilisateurId, @NotNull LocalDate dateTravail) {}
