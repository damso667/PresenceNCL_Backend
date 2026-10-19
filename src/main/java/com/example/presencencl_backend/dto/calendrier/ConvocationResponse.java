package com.example.presencencl_backend.dto.calendrier;
import com.example.presencencl_backend.entity.Convocation;
import java.time.LocalDate;
import java.util.UUID;
/**
 * Composant du backend PresenceNCL chargé de ConvocationResponse.
 */
public record ConvocationResponse(UUID id, UUID utilisateurId, String nom, String prenom, LocalDate dateTravail, boolean active) {
    public static ConvocationResponse depuis(Convocation c) { var u=c.getUtilisateur(); return new ConvocationResponse(c.getId(),u.getId(),u.getNom(),u.getPrenom(),c.getDateTravail(),c.isActive()); }
}
