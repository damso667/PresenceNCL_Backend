package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.calendrier.CalendrierResponse;
import com.example.presencencl_backend.dto.calendrier.JourFerieResponse;
import com.example.presencencl_backend.dto.calendrier.PeriodeAbsenceRequest;
import com.example.presencencl_backend.dto.calendrier.PeriodeAbsenceResponse;
import com.example.presencencl_backend.service.CalendrierService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Consultation du calendrier personnel et demandes de congé de l'utilisateur connecté. */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class CalendrierController {

    private final CalendrierService calendrierService;

    @GetMapping("/api/calendrier")
    public ResponseEntity<ApiResponse<CalendrierResponse>> calendrier(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        CalendrierResponse calendrier = calendrierService.calendrierPersonnel(id(jwt), debut, fin);
        return ResponseEntity.ok(ApiResponse.ok("Calendrier de la période", calendrier));
    }

    @GetMapping("/api/conges/mes-demandes")
    public ResponseEntity<ApiResponse<List<PeriodeAbsenceResponse>>> mesDemandes(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.ok("Mes demandes et périodes d'absence",
                calendrierService.mesDemandes(id(jwt))));
    }

    @PostMapping("/api/conges/demandes")
    public ResponseEntity<ApiResponse<PeriodeAbsenceResponse>> demander(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PeriodeAbsenceRequest requete) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Demande de congé transmise à l'administration",
                calendrierService.demanderConge(id(jwt), requete)));
    }

    @PatchMapping("/api/conges/demandes/{id}/annuler")
    public ResponseEntity<ApiResponse<PeriodeAbsenceResponse>> annuler(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Demande de congé annulée",
                calendrierService.annulerDemande(id(jwt), id)));
    }

    @GetMapping("/api/jours-feries")
    public ResponseEntity<ApiResponse<List<JourFerieResponse>>> joursFeries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return ResponseEntity.ok(ApiResponse.ok("Jours fériés actifs",
                calendrierService.joursFeriesPublics(debut, fin)));
    }

    private static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
