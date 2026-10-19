package com.example.presencencl_backend.dto.calendrier;

import com.example.presencencl_backend.enumerate.OrigineJourFerie;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Saisie d'un jour ferie par l'admin.
 *
 * @param origine OFFICIEL (ex : Tabaski, fin du Ramadan) ou ENTREPRISE (regle propre a l'entreprise).
 *                Absent : ENTREPRISE a la creation, inchange a la modification.
 */
public record JourFerieRequest(
        @NotNull LocalDate date,
        @NotBlank @Size(max = 120) String libelle,
        OrigineJourFerie origine
) {
}
