package com.example.presencencl_backend.dto.calendrier;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record JourFerieRequest(
        @NotNull LocalDate date,
        @NotBlank @Size(max = 120) String libelle
) {
}
