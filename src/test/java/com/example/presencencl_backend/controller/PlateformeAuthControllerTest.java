package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.plateforme.PlateformeAuthResponse;
import com.example.presencencl_backend.dto.plateforme.PlateformeConnexionRequest;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.service.LimiteurConnexion;
import com.example.presencencl_backend.service.PlateformeAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Limitation des connexions a la console plateforme : compteurs separes de ceux des entreprises (« #PLATEFORME »).
 */
class PlateformeAuthControllerTest {

    private static final String IP = "203.0.113.10";

    private final PlateformeAuthService service = mock(PlateformeAuthService.class);
    private final LimiteurConnexion limiteur = mock(LimiteurConnexion.class);
    private final PlateformeAuthController controleur = new PlateformeAuthController(service, limiteur);
    private final MockHttpServletRequest http = new MockHttpServletRequest();

    {
        http.setRemoteAddr(IP);
    }

    @Test
    void bloqueAvantToutAppelAuService() {
        when(limiteur.estBloque(IP, "#PLATEFORME", "proprio@exemple.com")).thenReturn(true);

        assertThatThrownBy(() -> controleur.connexion(requete(), http))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.TROP_DE_TENTATIVES));
        verifyNoInteractions(service);
    }

    @Test
    void compteSeulementLesIdentifiantsInvalides() {
        when(service.connecter(any())).thenThrow(new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES));
        assertThatThrownBy(() -> controleur.connexion(requete(), http)).isInstanceOf(ApiException.class);
        verify(limiteur).enregistrerEchec(IP, "#PLATEFORME", "proprio@exemple.com");
    }

    @Test
    void neComptePasLesAutresRefusEtRemetAZeroApresUnSucces() {
        when(service.connecter(any())).thenThrow(new ApiException(CodeErreur.COMPTE_DESACTIVE));
        assertThatThrownBy(() -> controleur.connexion(requete(), http)).isInstanceOf(ApiException.class);
        verify(limiteur, never()).enregistrerEchec(any(), any(), any());

        doReturn(new PlateformeAuthResponse("j", 3600, null)).when(service).connecter(any());
        assertThat(controleur.connexion(requete(), http).getStatusCode().value()).isEqualTo(200);
        verify(limiteur).enregistrerSucces("#PLATEFORME", "proprio@exemple.com");
    }

    private static PlateformeConnexionRequest requete() {
        return new PlateformeConnexionRequest(" Proprio@Exemple.com ", "phrase-de-passe-factice");
    }
}
