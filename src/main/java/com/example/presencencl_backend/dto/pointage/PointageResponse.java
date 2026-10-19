package com.example.presencencl_backend.dto.pointage;

import com.example.presencencl_backend.entity.Pointage;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.TypePointage;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Composant du backend PresenceNCL chargé de PointageResponse.
 */

public record PointageResponse(UUID id, LocalDate date, Instant horodatage, LocalTime heureLocale,
                               TypePointage type, StatutHoraire statut, long minutes, String explication) {
    public static PointageResponse depuis(Pointage p) {
        return new PointageResponse(p.getId(), p.getDateLocale(), p.getHorodatage(), p.getHeureLocale(),
                p.getType(), p.getStatut(), p.getMinutes(), p.getExplication());
    }
}
