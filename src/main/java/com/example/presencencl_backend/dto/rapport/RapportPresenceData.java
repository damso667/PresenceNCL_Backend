package com.example.presencencl_backend.dto.rapport;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
/**
 * Composant du backend PresenceNCL chargé de RapportPresenceData.
 */
public record RapportPresenceData(String entreprise, String fuseauHoraire, LocalDate debut, LocalDate fin,
        Instant genereLe, int employes, int journeesAttendues, double tauxPresence, int presents, int absents,
        int retards, int pointagesIncomplets, int conges, List<PresenceJourResponse> lignes) {}
