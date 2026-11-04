package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.plateforme.CreationEntrepriseRequest;
import com.example.presencencl_backend.dto.plateforme.EntrepriseCreeeResponse;
import com.example.presencencl_backend.dto.plateforme.EntreprisePlateformeResponse;
import com.example.presencencl_backend.dto.plateforme.JournalPlateformeResponse;
import com.example.presencencl_backend.dto.plateforme.ReactivationEntrepriseRequest;
import com.example.presencencl_backend.dto.plateforme.StatistiquesEntrepriseResponse;
import com.example.presencencl_backend.dto.plateforme.StatistiquesPlateformeResponse;
import com.example.presencencl_backend.dto.plateforme.SuspensionEntrepriseRequest;
import com.example.presencencl_backend.service.PlateformeEntrepriseService;
import com.example.presencencl_backend.service.PlateformeStatistiquesService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Console du proprietaire de la plateforme : entreprises clientes et journal de la plateforme (ROLE_PLATEFORME).
 */
@RestController
@RequestMapping("/api/plateforme")
@RequiredArgsConstructor
public class PlateformeEntrepriseController {

    static final int TAILLE_MAX_JOURNAL = 100;

    private final PlateformeEntrepriseService plateformeEntrepriseService;
    private final PlateformeStatistiquesService plateformeStatistiquesService;

    @PostMapping("/entreprises")
    public ResponseEntity<ApiResponse<EntrepriseCreeeResponse>> creer(@AuthenticationPrincipal Jwt jwt,
                                                                      @Valid @RequestBody CreationEntrepriseRequest requete) {
        EntrepriseCreeeResponse reponse = plateformeEntrepriseService.creer(PlateformeAuthController.compte(jwt), requete);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                "Entreprise créée. Notez les mots de passe : ils ne seront plus affichés", reponse));
    }

    @GetMapping("/entreprises")
    public ResponseEntity<ApiResponse<List<EntreprisePlateformeResponse>>> lister() {
        return ResponseEntity.ok(ApiResponse.ok("Entreprises", plateformeEntrepriseService.lister()));
    }

    @GetMapping("/entreprises/{id}")
    public ResponseEntity<ApiResponse<EntreprisePlateformeResponse>> detail(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Entreprise", plateformeEntrepriseService.detail(id)));
    }

    /** Exemple : GET /api/plateforme/entreprises/{id}/statistiques?jours=30 (7 à 90 jours). */
    @GetMapping("/entreprises/{id}/statistiques")
    public ResponseEntity<ApiResponse<StatistiquesEntrepriseResponse>> statistiquesEntreprise(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "" + PlateformeStatistiquesService.JOURS_PAR_DEFAUT) int jours) {
        return ResponseEntity.ok(ApiResponse.ok("Statistiques de l'entreprise",
                plateformeStatistiquesService.entreprise(id, jours)));
    }

    /** Exemple : GET /api/plateforme/statistiques?jours=30 (7 à 90 jours). */
    @GetMapping("/statistiques")
    public ResponseEntity<ApiResponse<StatistiquesPlateformeResponse>> statistiquesPlateforme(
            @RequestParam(defaultValue = "" + PlateformeStatistiquesService.JOURS_PAR_DEFAUT) int jours) {
        return ResponseEntity.ok(ApiResponse.ok("Statistiques de la plateforme",
                plateformeStatistiquesService.plateforme(jours)));
    }

    @PostMapping("/entreprises/{id}/suspendre")
    public ResponseEntity<ApiResponse<EntreprisePlateformeResponse>> suspendre(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody SuspensionEntrepriseRequest requete) {
        EntreprisePlateformeResponse reponse =
                plateformeEntrepriseService.suspendre(PlateformeAuthController.compte(jwt), id, requete.motif());
        return ResponseEntity.ok(ApiResponse.ok("Entreprise suspendue", reponse));
    }

    @PostMapping("/entreprises/{id}/reactiver")
    public ResponseEntity<ApiResponse<EntreprisePlateformeResponse>> reactiver(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody(required = false) ReactivationEntrepriseRequest requete) {
        String motif = requete == null ? null : requete.motif();
        EntreprisePlateformeResponse reponse =
                plateformeEntrepriseService.reactiver(PlateformeAuthController.compte(jwt), id, motif);
        return ResponseEntity.ok(ApiResponse.ok("Entreprise réactivée", reponse));
    }

    /** Exemple : GET /api/plateforme/journal?page=0&taille=50 (taille limitée à 100). */
    @GetMapping("/journal")
    public ResponseEntity<ApiResponse<PageResponse<JournalPlateformeResponse>>> journal(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int taille) {
        PageResponse<JournalPlateformeResponse> reponse = plateformeEntrepriseService.journal(
                Math.max(page, 0), Math.min(Math.max(taille, 1), TAILLE_MAX_JOURNAL));
        return ResponseEntity.ok(ApiResponse.ok("Journal de la plateforme", reponse));
    }
}
