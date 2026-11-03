package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.config.BootstrapProperties;
import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.auth.AuthResponse;
import com.example.presencencl_backend.dto.auth.ConnexionRequest;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.service.AuthService;
import com.example.presencencl_backend.service.LimiteurConnexion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Branchement de la limitation des connexions dans AuthController (sans Spring, sans base de donnees).
 */
class AuthControllerTest {

    private static final String IP = "203.0.113.9";

    private final AuthService authService = mock(AuthService.class);
    private final LimiteurConnexion limiteur = mock(LimiteurConnexion.class);
    private final AuthController controleur = new AuthController(authService, limiteur,
            new BootstrapProperties(null, null, null, null, "NCL", null, null));
    private final MockHttpServletRequest http = new MockHttpServletRequest();

    {
        http.setRemoteAddr(IP);
    }

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void bloqueAvantToutAppelAuServiceEtNeCompteRien() {
        when(limiteur.estBloque(IP, "NCL", "jean@ncl.cm")).thenReturn(true);

        assertThatThrownBy(() -> controleur.connexion(requete(" ncl "), http))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.TROP_DE_TENTATIVES));

        verifyNoInteractions(authService);
        verify(limiteur, never()).enregistrerEchec(any(), any(), any());
    }

    @Test
    void compteSeulementLesIdentifiantsInvalides() {
        when(authService.connecter(any())).thenThrow(new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES));
        assertThatThrownBy(() -> controleur.connexion(requete("NCL"), http)).isInstanceOf(ApiException.class);
        verify(limiteur).enregistrerEchec(IP, "NCL", "jean@ncl.cm");
    }

    @Test
    void neComptePasLesAutresRefus() {
        when(authService.connecter(any())).thenThrow(new ApiException(CodeErreur.COMPTE_DESACTIVE));
        assertThatThrownBy(() -> controleur.connexion(requete("NCL"), http)).isInstanceOf(ApiException.class);
        verify(limiteur, never()).enregistrerEchec(any(), any(), any());
    }

    @Test
    void unSuccesRemetLIdentifiantAZero() {
        when(authService.connecter(any())).thenReturn(
                new AuthResponse("a", "Bearer", 900, "r", null, false, null, null));

        assertThat(controleur.connexion(requete(null), http).getStatusCode().value()).isEqualTo(200);

        // sans code : meme compteur que le code historique (id:NCL:<identifiant>)
        verify(limiteur).enregistrerSucces("NCL", "jean@ncl.cm");
        verify(limiteur, never()).enregistrerEchec(any(), any(), any());
    }

    private static ConnexionRequest requete(String code) {
        return new ConnexionRequest("jean@ncl.cm", "MotDePasse-1", null, code);
    }
}
