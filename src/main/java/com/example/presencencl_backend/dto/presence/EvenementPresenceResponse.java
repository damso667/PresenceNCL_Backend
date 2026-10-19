package com.example.presencencl_backend.dto.presence;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.TypePointage;
import java.time.LocalTime;
import java.util.UUID;
/**
 * Composant du backend PresenceNCL chargé de EvenementPresenceResponse.
 */
public record EvenementPresenceResponse(UUID pointageId, TypePointage type, LocalTime heure,
        StatutHoraire statutHoraire, long ecartMinutes, boolean corrige, boolean ajouteParAdmin) {}
