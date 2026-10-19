package com.example.presencencl_backend.dto.rapport;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import java.time.LocalDate;
import java.util.List;
/**
 * Composant du backend PresenceNCL chargé de TableauBordResponse.
 */
public record TableauBordResponse(LocalDate date, String fuseauHoraire, int employesActifs,
        int employesAttendus, int presents, int absents, int retards, int pointagesIncomplets,
        int conges, int absencesJustifiees, int joursFeries, int joursRepos, int nonConvoques,
        double tauxPresence, List<PresenceJourResponse> alertes) {}
