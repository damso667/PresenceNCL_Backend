package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.auth.CompteCreeResponse;
import com.example.presencencl_backend.dto.auth.CreationCompteRequest;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.service.AdminCompteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Gestion des comptes par l'administrateur (role ADMIN exige par SecurityConfig sur /api/admin/**).
 */
@RestController
@RequestMapping("/api/admin/utilisateurs")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminCompteController de l’API.
 */
public class AdminCompteController {

    private final AdminCompteService adminCompteService;

    @PostMapping
    public ResponseEntity<ApiResponse<CompteCreeResponse>> creer(@AuthenticationPrincipal Jwt jwt,
                                                                 @Valid @RequestBody CreationCompteRequest requete) {
        CompteCreeResponse reponse = adminCompteService.creerCompte(adminId(jwt), requete);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Compte créé. Communiquez le mot de passe temporaire à l'employé", reponse));
    }

    @PostMapping("/{id}/reinitialiser-mot-de-passe")
    public ResponseEntity<ApiResponse<CompteCreeResponse>> reinitialiserMotDePasse(@AuthenticationPrincipal Jwt jwt,
                                                                                   @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Mot de passe réinitialisé",
                adminCompteService.reinitialiserMotDePasse(adminId(jwt), id)));
    }

    @PostMapping("/{id}/deverrouiller")
    public ResponseEntity<ApiResponse<UtilisateurResponse>> deverrouiller(@AuthenticationPrincipal Jwt jwt,
                                                                         @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Compte déverrouillé",
                adminCompteService.deverrouiller(adminId(jwt), id)));
    }

    @PostMapping("/{id}/reinitialiser-appareil")
    public ResponseEntity<ApiResponse<UtilisateurResponse>> reinitialiserAppareil(@AuthenticationPrincipal Jwt jwt,
                                                                                 @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Appareil dissocié. Le prochain téléphone utilisé sera lié au compte",
                adminCompteService.reinitialiserAppareil(adminId(jwt), id)));
    }

    private static UUID adminId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
