package com.example.presencencl_backend.dto.presence;
import com.example.presencencl_backend.enumerate.StatutPresenceJournee;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
public record PresenceJourResponse(UUID utilisateurId, String nom, String prenom, LocalDate date,
        StatutPresenceJournee statut, boolean jourOuvre, String contexte,
        LocalTime heureDebutPrevue, LocalTime heureFinPrevue, LocalTime heureLimiteArrivee,
        LocalTime heureEntree, LocalTime heureSortie, long minutesRetard, long minutesEcartDepart,
        Long dureePresenceMinutes, boolean aVerifier, List<EvenementPresenceResponse> evenements) {}
