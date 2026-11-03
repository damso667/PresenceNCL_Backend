package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.plateforme.ComptePlateformeResponse;
import com.example.presencencl_backend.dto.plateforme.PlateformeAuthResponse;
import com.example.presencencl_backend.dto.plateforme.PlateformeChangementMotDePasseRequest;
import com.example.presencencl_backend.dto.plateforme.PlateformeConnexionRequest;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.service.LimiteurConnexion;
import com.example.presencencl_backend.service.PlateformeAuthService;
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

/**
 * Authentification de la console du proprietaire de la plateforme (chaine de securite dediee, voir SecurityConfig).
 */
@Slf4j
@RestController
@RequestMapping("/api/plateforme/auth")
@RequiredArgsConstructor
public class PlateformeAuthController {

    /**
     * Pseudo-code entreprise du limiteur pour la console : les compteurs de la plateforme ne se melangent jamais avec
     * ceux d'une entreprise (un vrai code entreprise ne peut pas contenir « # »).
     */
    static final String CLE_LIMITEUR = "#PLATEFORME";

    private final PlateformeAuthService plateformeAuthService;
    private final LimiteurConnexion limiteurConnexion;

    /** Meme regle que la connexion des entreprises : limitation verifiee avant toute requete en base et tout bcrypt. */
    @PostMapping("/connexion")
    public ResponseEntity<ApiResponse<PlateformeAuthResponse>> connexion(
            @Valid @RequestBody PlateformeConnexionRequest requete, HttpServletRequest http) {
        String adresseIp = http.getRemoteAddr();
        String email = requete.emailNormalise();
        if (limiteurConnexion.estBloque(adresseIp, CLE_LIMITEUR, email)) {
            log.warn("Connexion à la console refusée (trop d'échecs) depuis {}", adresseIp);
            throw new ApiException(CodeErreur.TROP_DE_TENTATIVES);
        }
        PlateformeAuthResponse reponse;
        try {
            reponse = plateformeAuthService.connecter(requete);
        } catch (ApiException e) {
            if (e.getCode() == CodeErreur.IDENTIFIANTS_INVALIDES) {
                limiteurConnexion.enregistrerEchec(adresseIp, CLE_LIMITEUR, email);
            }
            throw e;
        }
        limiteurConnexion.enregistrerSucces(CLE_LIMITEUR, email);
        return ResponseEntity.ok(ApiResponse.ok("Connexion réussie", reponse));
    }

    @GetMapping("/moi")
    public ResponseEntity<ApiResponse<ComptePlateformeResponse>> moi(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.ok("Compte plateforme", plateformeAuthService.moi(compte(jwt))));
    }

    @PostMapping("/deconnexion")
    public ResponseEntity<ApiResponse<Void>> deconnexion(@AuthenticationPrincipal Jwt jwt) {
        plateformeAuthService.deconnecter(compte(jwt));
        return ResponseEntity.ok(ApiResponse.ok("Déconnexion réussie"));
    }

    @PostMapping("/mot-de-passe")
    public ResponseEntity<ApiResponse<PlateformeAuthResponse>> changerMotDePasse(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PlateformeChangementMotDePasseRequest requete) {
        PlateformeAuthResponse reponse = plateformeAuthService.changerMotDePasse(compte(jwt), requete);
        return ResponseEntity.ok(ApiResponse.ok("Mot de passe modifié. Vos autres sessions ont été fermées", reponse));
    }

    static UUID compte(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
