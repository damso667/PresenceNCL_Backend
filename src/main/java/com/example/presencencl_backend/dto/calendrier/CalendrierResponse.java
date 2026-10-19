package com.example.presencencl_backend.dto.calendrier;

import java.time.LocalDate;
import java.util.List;

public record CalendrierResponse(LocalDate debut, LocalDate fin,
                                List<JourFerieResponse> joursFeries,
                                List<PeriodeAbsenceResponse> mesPeriodes) {
}
