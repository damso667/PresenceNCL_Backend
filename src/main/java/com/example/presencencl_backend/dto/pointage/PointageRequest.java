package com.example.presencencl_backend.dto.pointage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record PointageRequest(@NotBlank @Size(max = 4000) String qrToken, @NotNull UUID requestId) {}
