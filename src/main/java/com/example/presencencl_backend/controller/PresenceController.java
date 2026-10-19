package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import com.example.presencencl_backend.service.PresenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

/** Consultation personnelle de la situation quotidienne calculée. */
@RestController @RequestMapping("/api/presences") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations PresenceController de l’API.
 */
public class PresenceController {
    private final PresenceService service;

    @GetMapping("/moi")
    public ResponseEntity<ApiResponse<PresenceJourResponse>> maPresence(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required=false) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.ok("Ma présence du jour",
                service.calculerPourEmploye(UUID.fromString(jwt.getSubject()), date)));
    }
}
