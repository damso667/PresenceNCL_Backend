package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.dto.employe.ChangementRoleRequest;
import com.example.presencencl_backend.dto.employe.DesactivationRequest;
import com.example.presencencl_backend.dto.employe.JournalAuditResponse;
import com.example.presencencl_backend.dto.employe.ModificationUtilisateurRequest;
import com.example.presencencl_backend.dto.employe.UtilisateurDetailResponse;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.service.EmployeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Gestion des employes par l'administrateur (role ADMIN exige par SecurityConfig sur /api/admin/**).
 * La creation de compte et les actions de securite (mot de passe, appareil) sont dans AdminCompteController.
 */
@RestController
@RequestMapping("/api/admin/utilisateurs")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminEmployeController de l’API.
 */
public class AdminEmployeController {

    private final EmployeService employeService;

    /**
     * Exemple : GET /api/admin/utilisateurs?q=paul&role=EMPLOYE&actif=true&page=0&taille=20&tri=nom&ordre=asc
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<UtilisateurResponse>>> rechercher(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean actif,
            @RequestParam(required = false) String departement,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            @RequestParam(defaultValue = "nom") String tri,
            @RequestParam(defaultValue = "asc") String ordre) {
        PageResponse<UtilisateurResponse> resultat =
                employeService.rechercher(q, role, actif, departement, page, taille, tri, ordre);
        return ResponseEntity.ok(ApiResponse.ok(resultat.totalElements() + " utilisateur(s) trouvé(s)", resultat));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<UtilisateurDetailResponse>> detail(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Fiche utilisateur", employeService.detail(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<UtilisateurDetailResponse>> modifier(@AuthenticationPrincipal Jwt jwt,
                                                                           @PathVariable UUID id,
                                                                           @Valid @RequestBody ModificationUtilisateurRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Utilisateur modifié",
                employeService.modifier(adminId(jwt), id, requete)));
    }

    @PatchMapping("/{id}/role")
    public ResponseEntity<ApiResponse<UtilisateurDetailResponse>> changerRole(@AuthenticationPrincipal Jwt jwt,
                                                                              @PathVariable UUID id,
                                                                              @Valid @RequestBody ChangementRoleRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Rôle mis à jour. L'utilisateur doit se reconnecter",
                employeService.changerRole(adminId(jwt), id, requete.role())));
    }

    /** Le corps est optionnel : { "motif": "Fin de contrat" } */
    @PostMapping("/{id}/desactiver")
    public ResponseEntity<ApiResponse<UtilisateurDetailResponse>> desactiver(@AuthenticationPrincipal Jwt jwt,
                                                                             @PathVariable UUID id,
                                                                             @Valid @RequestBody(required = false) DesactivationRequest requete) {
        String motif = requete == null ? null : requete.motif();
        return ResponseEntity.ok(ApiResponse.ok("Compte désactivé. Ses sessions ont été fermées",
                employeService.desactiver(adminId(jwt), id, motif)));
    }

    @PostMapping("/{id}/reactiver")
    public ResponseEntity<ApiResponse<UtilisateurDetailResponse>> reactiver(@AuthenticationPrincipal Jwt jwt,
                                                                            @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Compte réactivé",
                employeService.reactiver(adminId(jwt), id)));
    }

    @GetMapping("/{id}/historique")
    public ResponseEntity<ApiResponse<PageResponse<JournalAuditResponse>>> historique(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return ResponseEntity.ok(ApiResponse.ok("Historique du compte", employeService.historique(id, page, taille)));
    }

    private static UUID adminId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
