package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.plateforme.PlateformeAuthResponse;
import com.example.presencencl_backend.dto.plateforme.PlateformeChangementMotDePasseRequest;
import com.example.presencencl_backend.dto.plateforme.PlateformeConnexionRequest;
import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.ComptePlateformeRepository;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Connexion a la console plateforme : reponse identique pour un email inconnu / un compte verrouille / un mauvais
 * mot de passe, verrouillage apres N echecs, version de session. Sans Spring ni base ; valeurs factices.
 */
class PlateformeAuthServiceTest {

    private static final UUID COMPTE = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final String EMAIL = "proprio@exemple.com";
    private static final String BON = "bonne-phrase-de-passe-factice";

    private final ComptePlateformeRepository repository = mock(ComptePlateformeRepository.class);
    private final MotDePasseService motDePasseService = mock(MotDePasseService.class);
    private final JwtPlateformeService jwtPlateformeService = mock(JwtPlateformeService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final PlateformeAuthService service = new PlateformeAuthService(repository, motDePasseService,
            jwtPlateformeService, auditService, new SecuriteProperties("secret-de-test-unitaire-factice-0123456789",
            "presencencl-test", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofHours(12), 3,
            Duration.ofMinutes(15), List.of(), false));

    {
        when(motDePasseService.correspond(eq(BON), any())).thenReturn(true);
        when(jwtPlateformeService.generer(any())).thenReturn("jeton-plateforme");
    }

    @Test
    void emailInconnuSimuleLaVerificationEtRefuse() {
        when(repository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.empty());

        verifierRefus(() -> service.connecter(new PlateformeConnexionRequest(" Proprio@Exemple.com ", "x")),
                CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(motDePasseService).simulerVerification("x");
        verify(auditService).enregistrer(eq(ActionAudit.PLATEFORME_CONNEXION_ECHOUEE), isNull(), isNull(), any());
    }

    @Test
    void compteVerrouilleMemeReponseSansVerifierLeMotDePasse() {
        ComptePlateforme compte = compte();
        compte.setVerrouilleJusquA(Instant.now().plusSeconds(600));
        when(repository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(compte));

        verifierRefus(() -> service.connecter(new PlateformeConnexionRequest(EMAIL, BON)), CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(motDePasseService).simulerVerification(BON);
        verify(motDePasseService, never()).correspond(any(), any());
    }

    @Test
    void verrouilleApresNEchecs() {
        ComptePlateforme compte = compte();
        when(repository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(compte));

        for (int i = 0; i < 3; i++) {
            verifierRefus(() -> service.connecter(new PlateformeConnexionRequest(EMAIL, "mauvais")),
                    CodeErreur.IDENTIFIANTS_INVALIDES);
        }

        assertThat(compte.estVerrouille(Instant.now())).isTrue();
        assertThat(compte.getTentativesEchouees()).isZero();
        verify(auditService).enregistrer(eq(ActionAudit.PLATEFORME_COMPTE_VERROUILLE), isNull(), eq(COMPTE), any());
        // verrouille : meme le bon mot de passe est refuse
        verifierRefus(() -> service.connecter(new PlateformeConnexionRequest(EMAIL, BON)), CodeErreur.IDENTIFIANTS_INVALIDES);
        verify(jwtPlateformeService, never()).generer(any());
    }

    @Test
    void succesRemetLesTentativesAZeroEtEmetUnJetonDUneHeure() {
        ComptePlateforme compte = compte();
        compte.setTentativesEchouees(2);
        when(repository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(compte));

        PlateformeAuthResponse reponse = service.connecter(new PlateformeConnexionRequest(EMAIL, BON));

        assertThat(reponse.jetonAcces()).isEqualTo("jeton-plateforme");
        assertThat(reponse.expireDans()).isEqualTo(3600);
        assertThat(reponse.compte().email()).isEqualTo(EMAIL);
        assertThat(compte.getTentativesEchouees()).isZero();
        assertThat(compte.getDerniereConnexion()).isNotNull();
        verify(auditService).enregistrer(eq(ActionAudit.PLATEFORME_CONNEXION_REUSSIE), eq(COMPTE), eq(COMPTE), any());
    }

    @Test
    void compteDesactiveRefuseApresDesIdentifiantsValides() {
        ComptePlateforme compte = compte();
        compte.setActif(false);
        when(repository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(compte));

        verifierRefus(() -> service.connecter(new PlateformeConnexionRequest(EMAIL, BON)), CodeErreur.COMPTE_DESACTIVE);
        verify(jwtPlateformeService, never()).generer(any());
    }

    @Test
    void laDeconnexionInvalideLesJetons() {
        ComptePlateforme compte = compte();
        when(repository.findById(COMPTE)).thenReturn(Optional.of(compte));

        service.deconnecter(COMPTE);

        assertThat(compte.getVersionJeton()).isEqualTo(1);
        verify(auditService).enregistrer(eq(ActionAudit.PLATEFORME_DECONNEXION), eq(COMPTE), eq(COMPTE), any());
    }

    @Test
    void changementDeMotDePasse() {
        ComptePlateforme compte = compte();
        when(repository.findById(COMPTE)).thenReturn(Optional.of(compte));
        when(motDePasseService.hacher("nouvelle-phrase-de-passe")).thenReturn("{bcrypt}nouveau");

        verifierRefus(() -> service.changerMotDePasse(COMPTE,
                new PlateformeChangementMotDePasseRequest("mauvais", "nouvelle-phrase-de-passe")),
                CodeErreur.MOT_DE_PASSE_ACTUEL_INCORRECT);
        verifierRefus(() -> service.changerMotDePasse(COMPTE, new PlateformeChangementMotDePasseRequest(BON, BON)),
                CodeErreur.MOT_DE_PASSE_IDENTIQUE);
        verifierRefus(() -> service.changerMotDePasse(COMPTE, new PlateformeChangementMotDePasseRequest(BON, "court-15-carac.")),
                CodeErreur.MOT_DE_PASSE_TROP_FAIBLE);
        assertThat(compte.getVersionJeton()).as("aucun refus ne change la session").isZero();

        PlateformeAuthResponse reponse = service.changerMotDePasse(COMPTE,
                new PlateformeChangementMotDePasseRequest(BON, "nouvelle-phrase-de-passe"));

        assertThat(reponse.jetonAcces()).isEqualTo("jeton-plateforme");
        assertThat(compte.getMotDePasse()).isEqualTo("{bcrypt}nouveau");
        assertThat(compte.getVersionJeton()).as("les anciens jetons sont invalides").isEqualTo(1);
        verify(auditService).enregistrer(eq(ActionAudit.PLATEFORME_MDP_CHANGE), eq(COMPTE), eq(COMPTE), any());
    }

    private static ComptePlateforme compte() {
        ComptePlateforme compte = new ComptePlateforme();
        ReflectionTestUtils.setField(compte, "id", COMPTE);
        compte.setEmail(EMAIL);
        compte.setMotDePasse("{bcrypt}hash");
        return compte;
    }

    private static void verifierRefus(ThrowableAssert.ThrowingCallable appel, CodeErreur code) {
        assertThatThrownBy(appel)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(code));
    }
}
