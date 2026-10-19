package com.example.presencencl_backend.dto.pointage;

import java.time.Instant;

public record QrBorneResponse(String token, Instant emisLe, Instant expireLe) {}
