package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.config.BootstrapProperties;
import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.auth.AuthResponse;
import com.example.presencencl_backend.dto.auth.ChangementMotDePasseRequest;
import com.example.presencencl_backend.dto.auth.ConnexionRequest;
import com.example.presencencl_backend.dto.auth.DeconnexionRequest;
import com.example.presencencl_backend.dto.auth.RafraichirRequest;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.service.AuthService;
import com.example.presencencl_backend.service.JwtService;
import com.example.presencencl_backend.service.LimiteurConnexion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AuthController de l’API.
 */
public class AuthController {

    private final AuthService authService;
    private final LimiteurConnexion limiteurConnexion;
    private final BootstrapProperties bootstrapProperties;

    /**
     * La limitation est verifiee AVANT toute requete en base et tout calcul bcrypt ; seuls les refus
     * IDENTIFIANTS_INVALIDES sont comptes. Un refus 429 n'est pas audite (il serait lui-meme un moyen de saturer
     * le journal) : simple avertissement dans les logs.
     */
    @PostMapping("/connexion")
    public ResponseEntity<ApiResponse<AuthResponse>> connexion(@Valid @RequestBody ConnexionRequest requete,
                                                               HttpServletRequest http) {
        String adresseIp = http.getRemoteAddr();
        // sans code = entreprise historique : un compte n'a qu'un seul compteur (id:NCL:<identifiant>)
        String code = requete.codeEntrepriseNormalise() != null
                ? requete.codeEntrepriseNormalise()
                : bootstrapProperties.codeEntreprise();
        if (limiteurConnexion.estBloque(adresseIp, code, requete.identifiant())) {
            log.warn("Connexion refusée (trop d'échecs) depuis {}", adresseIp);
            throw new ApiException(CodeErreur.TROP_DE_TENTATIVES);
        }
        AuthResponse reponse;
        try {
            reponse = ContexteEntreprise.enModeRacine(() -> authService.connecter(requete));
        } catch (ApiException e) {
            if (e.getCode() == CodeErreur.IDENTIFIANTS_INVALIDES) {
                limiteurConnexion.enregistrerEchec(adresseIp, code, requete.identifiant());
            }
            throw e;
        }
        limiteurConnexion.enregistrerSucces(code, requete.identifiant());
        String message = reponse.doitChangerMotDePasse()
                ? "Connexion réussie. Vous devez changer votre mot de passe"
                : "Connexion réussie";
        return ResponseEntity.ok(ApiResponse.ok(message, reponse));
    }

    @PostMapping("/rafraichir")
    public ResponseEntity<ApiResponse<AuthResponse>> rafraichir(@Valid @RequestBody RafraichirRequest requete) {
        AuthResponse reponse = ContexteEntreprise.enModeRacine(() -> authService.rafraichir(requete));
        return ResponseEntity.ok(ApiResponse.ok("Session renouvelée", reponse));
    }

    @PostMapping("/deconnexion")
    public ResponseEntity<ApiResponse<Void>> deconnexion(@Valid @RequestBody DeconnexionRequest requete) {
        ContexteEntreprise.enModeRacine(() -> {
            authService.deconnecter(requete.refreshToken());
            return null;
        });
        return ResponseEntity.ok(ApiResponse.ok("Déconnexion réussie"));
    }

    @PostMapping("/mot-de-passe")
    public ResponseEntity<ApiResponse<AuthResponse>> changerMotDePasse(@AuthenticationPrincipal Jwt jwt,
                                                                       @Valid @RequestBody ChangementMotDePasseRequest requete) {
        AuthResponse reponse = authService.changerMotDePasse(
                UUID.fromString(jwt.getSubject()), jwt.getClaimAsString(JwtService.CLAIM_APPAREIL), requete);
        return ResponseEntity.ok(ApiResponse.ok("Mot de passe modifié. Vos autres sessions ont été fermées", reponse));
    }

    @GetMapping("/moi")
    public ResponseEntity<ApiResponse<UtilisateurResponse>> moi(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.ok("Profil", authService.moi(UUID.fromString(jwt.getSubject()))));
    }
}
