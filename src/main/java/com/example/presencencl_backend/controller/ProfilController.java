package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.dto.employe.ModificationProfilRequest;
import com.example.presencencl_backend.service.EmployeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Profil de l'utilisateur connecte (employe ou admin). Necessite un mot de passe deja change.
 */
@RestController
@RequestMapping("/api/profil")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations ProfilController de l’API.
 */
public class ProfilController {

    private final EmployeService employeService;

    @GetMapping
    public ResponseEntity<ApiResponse<UtilisateurResponse>> profil(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.ok("Mon profil", employeService.profil(utilisateurId(jwt))));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<UtilisateurResponse>> modifier(@AuthenticationPrincipal Jwt jwt,
                                                                     @Valid @RequestBody ModificationProfilRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Profil mis à jour",
                employeService.modifierProfil(utilisateurId(jwt), requete)));
    }

    private static UUID utilisateurId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
