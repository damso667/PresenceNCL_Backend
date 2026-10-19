package com.example.presencencl_backend.dto.pointage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Composant du backend PresenceNCL chargé de PointageRequest.
 */

public record PointageRequest(@NotBlank @Size(max = 4000) String qrToken, @NotNull UUID requestId) {}
