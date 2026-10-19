package com.example.presencencl_backend.dto.parametres;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Modification des parametres generaux (PUT : envoyer tous les champs).
 */
public record ModificationParametresRequest(
        @Size(max = 150, message = "Le nom de l'entreprise ne doit pas dépasser 150 caractères")
        String nomEntreprise,

        @NotBlank(message = "Le fuseau horaire est obligatoire (ex : Africa/Douala)")
        @Size(max = 50, message = "Fuseau horaire trop long")
        String fuseauHoraire,

        @NotNull(message = "La tolérance de retard est obligatoire (en minutes, 0 si aucune)")
        @Min(value = 0, message = "La tolérance ne peut pas être négative")
        @Max(value = 120, message = "La tolérance ne peut pas dépasser 120 minutes")
        Integer toleranceRetardMinutes
) {
}
