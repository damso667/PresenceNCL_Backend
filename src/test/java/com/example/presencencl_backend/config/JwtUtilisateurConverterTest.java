package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.exception.EntrepriseSuspendueException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Conversion d'un JWT en utilisateur authentifie : chargement dans l'entreprise du jeton, transition des jetons
 * sans entreprise, refus des entreprises absentes, reservees ou suspendues (sans base de donnees, sans Spring).
 * Apres chaque refus, le contexte d'entreprise doit rester ferme.
 */
class JwtUtilisateurConverterTest {

    private static final UUID UTILISATEUR = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ENTREPRISE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID AUTRE_ENTREPRISE = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final Instant DEMARRAGE = Instant.parse("2026-11-02T10:00:00Z");

    private final UtilisateurRepository repository = mock(UtilisateurRepository.class);
    private final EntrepriseRepository entrepriseRepository = mock(EntrepriseRepository.class);
    private final JwtUtilisateurConverter converter =
            new JwtUtilisateurConverter(repository, entrepriseRepository, DEMARRAGE);

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    // ------------------------------------------------------------------ jeton avec entreprise

    @Test
    void chargeLUtilisateurDansLEntrepriseDuJetonPuisLaPose() {
        UUID[] contexteAuChargement = new UUID[2];
        when(repository.findById(UTILISATEUR)).thenAnswer(appel -> {
            contexteAuChargement[0] = ContexteEntreprise.courante();
            return Optional.of(utilisateur(ENTREPRISE));
        });
        when(entrepriseRepository.findById(ENTREPRISE)).thenAnswer(appel -> {
            contexteAuChargement[1] = ContexteEntreprise.courante();
            return Optional.of(entreprise(ENTREPRISE, StatutEntreprise.ACTIVE));
        });

        AbstractAuthenticationToken jeton = converter.convert(jwtAvecEntreprise(ENTREPRISE.toString()));

        assertThat(contexteAuChargement).containsExactly(ENTREPRISE, ENTREPRISE);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ENTREPRISE);
        assertThat(jeton.getName()).isEqualTo(UTILISATEUR.toString());
        assertThat(jeton.getAuthorities()).extracting(a -> a.getAuthority()).containsExactly("ROLE_EMPLOYE");
    }

    @Test
    void refuseUnJetonDontLEntrepriseNEstPasCelleDeLUtilisateur() {
        // ne peut arriver que si le filtre @TenantId etait contourne : double verification
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(utilisateur(AUTRE_ENTREPRISE)));
        entrepriseActive(AUTRE_ENTREPRISE);

        verifierRefus(jwtAvecEntreprise(ENTREPRISE.toString()), InvalidBearerTokenException.class);
        verify(entrepriseRepository, never()).findById(any());
    }

    @Test
    void refuseUnUtilisateurAbsentDeLEntrepriseDuJeton() {
        // filtre @TenantId : l'utilisateur de B est invisible quand le jeton annonce A
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.empty());

        verifierRefus(jwtAvecEntreprise(ENTREPRISE.toString()), InvalidBearerTokenException.class);
    }

    @Test
    void refuseUneEntrepriseDeJetonInvalideOuReservee() {
        for (String ent : new String[]{"pas-un-uuid", "", ContexteEntreprise.FERME.toString(),
                ContexteEntreprise.RACINE.toString()}) {
            verifierRefus(jwtAvecEntreprise(ent), InvalidBearerTokenException.class);
        }
        verify(repository, never()).findById(any());
    }

    // ------------------------------------------------------------------ transition (jeton sans entreprise)

    @Test
    void jetonSansEntrepriseEmisAvantLeDemarrageEstChargeEnModeRacine() {
        UUID[] contexteAuChargement = new UUID[1];
        when(repository.findById(UTILISATEUR)).thenAnswer(appel -> {
            contexteAuChargement[0] = ContexteEntreprise.courante();
            return Optional.of(utilisateur(ENTREPRISE));
        });
        entrepriseActive(ENTREPRISE);

        converter.convert(jwtSansEntreprise(DEMARRAGE.minusSeconds(60)));

        assertThat(contexteAuChargement[0]).isEqualTo(ContexteEntreprise.RACINE);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ENTREPRISE);
    }

    @Test
    void jetonSansEntrepriseEmisApresLeDemarrageEstRefuse() {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(utilisateur(ENTREPRISE)));
        entrepriseActive(ENTREPRISE);

        verifierRefus(jwtSansEntreprise(DEMARRAGE), InvalidBearerTokenException.class);
        verifierRefus(jwtSansEntreprise(DEMARRAGE.plusSeconds(1)), InvalidBearerTokenException.class);
        verifierRefus(jwtSansEntreprise(null), InvalidBearerTokenException.class);
        verify(repository, never()).findById(any());
    }

    @Test
    void refuseUnUtilisateurSansEntreprise() {
        verifierRefusTransition(null);
    }

    @Test
    void refuseLEntrepriseFermee() {
        verifierRefusTransition(ContexteEntreprise.FERME);
    }

    @Test
    void refuseLEntrepriseRacine() {
        verifierRefusTransition(ContexteEntreprise.RACINE);
    }

    // ------------------------------------------------------------------ etat du compte et de l'entreprise

    @Test
    void refuseUnUtilisateurInconnu() {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.empty());
        verifierRefus(jwtSansEntreprise(DEMARRAGE.minusSeconds(60)), InvalidBearerTokenException.class);
    }

    @Test
    void refuseUneVersionDeSessionPerimee() {
        Utilisateur u = utilisateur(ENTREPRISE);
        u.setVersionJeton(1);
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(u));
        entrepriseActive(ENTREPRISE);

        verifierRefus(jwtAvecEntreprise(ENTREPRISE.toString()), InvalidBearerTokenException.class);
    }

    @Test
    void refuseUneEntrepriseInconnue() {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(utilisateur(ENTREPRISE)));
        when(entrepriseRepository.findById(ENTREPRISE)).thenReturn(Optional.empty());

        verifierRefus(jwtAvecEntreprise(ENTREPRISE.toString()), InvalidBearerTokenException.class);
    }

    @Test
    void entrepriseSuspendueDonneUneExceptionDedieeEtNePosePasLeContexte() {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(utilisateur(ENTREPRISE)));
        when(entrepriseRepository.findById(ENTREPRISE))
                .thenReturn(Optional.of(entreprise(ENTREPRISE, StatutEntreprise.SUSPENDUE)));

        verifierRefus(jwtAvecEntreprise(ENTREPRISE.toString()), EntrepriseSuspendueException.class);
        verifierRefus(jwtSansEntreprise(DEMARRAGE.minusSeconds(60)), EntrepriseSuspendueException.class);
    }

    @Test
    void refuseDeChargerDansUneTransactionDejaOuverte() {
        TransactionSynchronizationManager.setActualTransactionActive(true);

        assertThatThrownBy(() -> converter.convert(jwtAvecEntreprise(ENTREPRISE.toString())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Contexte d'entreprise modifié dans une transaction déjà ouverte");
        verify(repository, never()).findById(any());
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    // ------------------------------------------------------------------ outils

    private void verifierRefusTransition(UUID entrepriseId) {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(utilisateur(entrepriseId)));
        verifierRefus(jwtSansEntreprise(DEMARRAGE.minusSeconds(60)), InvalidBearerTokenException.class);
        verify(entrepriseRepository, never()).findById(any());
    }

    private void verifierRefus(Jwt jwt, Class<? extends Exception> attendue) {
        assertThatThrownBy(() -> converter.convert(jwt)).isInstanceOf(attendue);
        // (Spring Security 7 remplace le message par « Invalid token » : seul le type est verifie)
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    private void entrepriseActive(UUID id) {
        when(entrepriseRepository.findById(id)).thenReturn(Optional.of(entreprise(id, StatutEntreprise.ACTIVE)));
    }

    private static Utilisateur utilisateur(UUID entrepriseId) {
        Utilisateur u = new Utilisateur();
        ReflectionTestUtils.setField(u, "id", UTILISATEUR);
        ReflectionTestUtils.setField(u, "entrepriseId", entrepriseId);
        u.setRole(Role.EMPLOYE);
        u.setDoitChangerMdp(false);
        u.setVersionJeton(0);
        return u;
    }

    private static Entreprise entreprise(UUID id, StatutEntreprise statut) {
        Entreprise e = new Entreprise();
        ReflectionTestUtils.setField(e, "id", id);
        e.setStatut(statut);
        return e;
    }

    private static Jwt jwtAvecEntreprise(String entreprise) {
        return Jwt.withTokenValue("jeton-de-test")
                .header("alg", "HS256")
                .subject(UTILISATEUR.toString())
                .issuedAt(DEMARRAGE.plusSeconds(30))
                .claim(JwtService.CLAIM_VERSION, 0)
                .claim(JwtService.CLAIM_ENTREPRISE, entreprise)
                .build();
    }

    private static Jwt jwtSansEntreprise(Instant emisLe) {
        Jwt.Builder builder = Jwt.withTokenValue("jeton-de-test")
                .header("alg", "HS256")
                .subject(UTILISATEUR.toString())
                .claim(JwtService.CLAIM_VERSION, 0);
        if (emisLe != null) {
            builder.issuedAt(emisLe);
        }
        return builder.build();
    }
}
