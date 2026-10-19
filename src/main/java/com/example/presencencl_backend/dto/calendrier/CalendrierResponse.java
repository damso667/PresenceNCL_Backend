package com.example.presencencl_backend.dto.calendrier;

import java.time.LocalDate;
import java.util.List;

/**
 * Composant du backend PresenceNCL chargé de CalendrierResponse.
 */

public record CalendrierResponse(LocalDate debut, LocalDate fin,
                                List<JourFerieResponse> joursFeries,
                                List<PeriodeAbsenceResponse> mesPeriodes) {
}
