package com.example.presencencl_backend.dto.pointage;

import java.time.Instant;

/**
 * Composant du backend PresenceNCL chargé de QrBorneResponse.
 */

public record QrBorneResponse(String token, Instant emisLe, Instant expireLe) {}
