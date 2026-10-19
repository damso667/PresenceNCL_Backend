package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.presence.*;
import com.example.presencencl_backend.enumerate.StatutPresenceJournee;
import com.example.presencencl_backend.service.PresenceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Consultation et correction des synthèses de présence (ADMIN uniquement par SecurityConfig). */
@RestController @RequestMapping("/api/admin/presences") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminPresenceController de l’API.
 */
public class AdminPresenceController {
    private final PresenceService service;

    @GetMapping
    public ResponseEntity<ApiResponse<List<PresenceJourResponse>>> lister(
            @RequestParam(required=false) LocalDate date,
            @RequestParam(required=false) StatutPresenceJournee statut) {
        return ResponseEntity.ok(ApiResponse.ok("Présences calculées", service.calculerPourAdmin(date, statut)));
    }

    @GetMapping("/{utilisateurId}/{date}/corrections")
    public ResponseEntity<ApiResponse<List<CorrectionPointageResponse>>> historique(
            @PathVariable UUID utilisateurId, @PathVariable LocalDate date) {
        return ResponseEntity.ok(ApiResponse.ok("Historique des corrections",
                service.historiqueCorrections(utilisateurId, date)));
    }

    @PostMapping("/{utilisateurId}/{date}/corrections")
    public ResponseEntity<ApiResponse<CorrectionPointageResponse>> corriger(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID utilisateurId, @PathVariable LocalDate date,
            @Valid @RequestBody CorrectionPointageRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Correction enregistrée et historisée",
                service.corriger(UUID.fromString(jwt.getSubject()), utilisateurId, date, request)));
    }
}
