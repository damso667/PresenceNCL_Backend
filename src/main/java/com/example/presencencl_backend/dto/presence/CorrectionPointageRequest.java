package com.example.presencencl_backend.dto.presence;
import com.example.presencencl_backend.enumerate.TypePointage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.util.UUID;
/**
 * Composant du backend PresenceNCL chargé de CorrectionPointageRequest.
 */
public record CorrectionPointageRequest(
        UUID pointageId,
        UUID correctionId,
        @NotNull TypePointage type,
        @NotNull LocalTime heure,
        @NotBlank @Size(max=500) String motif
) {}
