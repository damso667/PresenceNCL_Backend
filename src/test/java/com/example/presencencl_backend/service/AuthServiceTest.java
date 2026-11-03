package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.BootstrapProperties;
import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.auth.AuthResponse;
import com.example.presencencl_backend.dto.auth.ConnexionRequest;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Connexion avec ou sans code entreprise (sans base de donnees, sans Spring).
 */
class AuthServiceTest {

    private static final UUID ENTREPRISE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID UTILISATEUR = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID AUTRE_ENTREPRISE = UUID.fromString("55555555-5555-5555-5555-555555555555");

    private final UtilisateurRepository utilisateurRepository = mock(UtilisateurRepository.class);
    private final EntrepriseRepository entrepriseRepository = mock(EntrepriseRepository.class);
    private final MotDePasseService motDePasseService = mock(MotDePasseService.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
    private final AuditService auditService = mock(AuditService.class);

    @Test
    void codeObligatoireAbsentEstRefuseSansLectureNiBcrypt() {
        AuthService service = service(true);

        verifierRefus(() -> service.connecter(requete("jean@ncl.cm", "  ")), CodeErreur.CODE_ENTREPRISE_REQUIS);
        verifyNoInteractions(utilisateurRepository, entrepriseRepository, motDePasseService);
    }

    @Test
    void codeInconnuRepondCommeUnMauvaisMotDePasse() {
        when(entrepriseRepository.findByCode("XYZ")).thenReturn(Optional.empty());

        verifierRefus(() -> service(false).connecter(requete("jean@ncl.cm", " xyz ")), CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(motDePasseService).simulerVerification("MotDePasse-1");
        verify(auditService).enregistrer(eq(ActionAudit.CONNEXION_ECHOUEE), isNull(), isNull(), anyString());
        verifyNoInteractions(utilisateurRepository);
    }

    @Test
    void avecCodeLIdentifiantEstChercheDansCetteEntrepriseSeulement() {
        Entreprise abc = entreprise(AUTRE_ENTREPRISE, "ABC");
        when(entrepriseRepository.findByCode("ABC")).thenReturn(Optional.of(abc));
        when(utilisateurRepository.findByEntrepriseIdAndMatriculeIgnoreCase(AUTRE_ENTREPRISE, "MAT-01"))
                .thenReturn(List.of(utilisateur()));

        // mauvais mot de passe (correspond renvoie false par defaut)
        verifierRefus(() -> service(false).connecter(requete(" MAT-01 ", "abc")), CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(utilisateurRepository).findByEntrepriseIdAndMatriculeIgnoreCase(AUTRE_ENTREPRISE, "MAT-01");
        verify(entrepriseRepository, never()).findByCode("NCL");
        verify(motDePasseService).correspond(eq("MotDePasse-1"), any());
    }

    @Test
    void avecCodeUnIdentifiantAbsentDeLEntrepriseEstInconnu() {
        when(entrepriseRepository.findByCode("NCL")).thenReturn(Optional.of(entreprise()));
        when(utilisateurRepository.findByEntrepriseIdAndEmailIgnoreCase(ENTREPRISE, "jean@ncl.cm")).thenReturn(List.of());

        verifierRefus(() -> service(false).connecter(requete("jean@ncl.cm", "NCL")), CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(motDePasseService).simulerVerification("MotDePasse-1");
        verify(auditService).enregistrerPour(eq(ENTREPRISE), eq(ActionAudit.CONNEXION_ECHOUEE), isNull(), isNull(),
                anyString());
    }

    @Test
    void sansCodeSeuleLEntrepriseHistoriqueEstCherchee() {
        when(entrepriseRepository.findByCode("NCL")).thenReturn(Optional.of(entreprise()));
        when(utilisateurRepository.findByEntrepriseIdAndEmailIgnoreCase(ENTREPRISE, "jean@ncl.cm"))
                .thenReturn(List.of(utilisateur()));

        // code vide = absent = entreprise historique (BootstrapProperties « ncl » -> NCL)
        verifierRefus(() -> service(false).connecter(requete("jean@ncl.cm", " ")), CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(entrepriseRepository).findByCode("NCL");
        verify(utilisateurRepository).findByEntrepriseIdAndEmailIgnoreCase(ENTREPRISE, "jean@ncl.cm");
        verify(motDePasseService).correspond(eq("MotDePasse-1"), any());
    }

    @Test
    void sansCodeEtSansEntrepriseHistoriqueRienNEstCherche() {
        when(entrepriseRepository.findByCode("NCL")).thenReturn(Optional.empty());

        verifierRefus(() -> service(false).connecter(requete("jean@ncl.cm", null)), CodeErreur.IDENTIFIANTS_INVALIDES);

        verify(motDePasseService).simulerVerification("MotDePasse-1");
        verifyNoInteractions(utilisateurRepository);
    }

    @Test
    void laReponseDeConnexionContientLEntreprise() {
        when(entrepriseRepository.findByCode("NCL")).thenReturn(Optional.of(entreprise()));
        when(entrepriseRepository.findById(ENTREPRISE)).thenReturn(Optional.of(entreprise()));
        when(utilisateurRepository.findByEntrepriseIdAndEmailIgnoreCase(ENTREPRISE, "jean@ncl.cm"))
                .thenReturn(List.of(utilisateur()));
        when(motDePasseService.correspond(any(), any())).thenReturn(true);
        when(jwtService.generer(any(), any())).thenReturn("jeton");
        when(refreshTokenService.creer(any(), any(), any(), any()))
                .thenReturn(new RefreshTokenService.JetonGenere("refresh", Instant.now()));

        AuthResponse reponse = service(false).connecter(requete("jean@ncl.cm", "NCL"));

        assertThat(reponse.entreprise().code()).isEqualTo("NCL");
        assertThat(reponse.entreprise().nom()).isEqualTo("PresenceNCL");
    }

    // ------------------------------------------------------------------ outils

    private AuthService service(boolean codeObligatoire) {
        SecuriteProperties props = new SecuriteProperties("secret-de-test-unitaire-factice-0123456789", "presencencl-test",
                Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofHours(12), 5, Duration.ofMinutes(15),
                List.of(), codeObligatoire);
        return new AuthService(utilisateurRepository, entrepriseRepository,
                new BootstrapProperties(null, null, null, null, "ncl", null, null), motDePasseService, jwtService,
                refreshTokenService, auditService, props);
    }

    private static void verifierRefus(org.assertj.core.api.ThrowableAssert.ThrowingCallable appel, CodeErreur code) {
        assertThatThrownBy(appel)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(code));
    }

    private static ConnexionRequest requete(String identifiant, String code) {
        return new ConnexionRequest(identifiant, "MotDePasse-1", null, code);
    }

    private static Entreprise entreprise() {
        return entreprise(ENTREPRISE, "NCL");
    }

    private static Entreprise entreprise(UUID id, String code) {
        Entreprise e = new Entreprise();
        ReflectionTestUtils.setField(e, "id", id);
        e.setCode(code);
        e.setNom("PresenceNCL");
        e.setStatut(StatutEntreprise.ACTIVE);
        return e;
    }

    private static Utilisateur utilisateur() {
        Utilisateur u = new Utilisateur();
        ReflectionTestUtils.setField(u, "id", UTILISATEUR);
        ReflectionTestUtils.setField(u, "entrepriseId", ENTREPRISE);
        u.setRole(Role.ADMIN);
        u.setMotDePasse("{bcrypt}factice");
        return u;
    }
}
