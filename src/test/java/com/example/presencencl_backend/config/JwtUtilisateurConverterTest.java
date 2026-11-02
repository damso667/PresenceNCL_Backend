package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Conversion d'un JWT en utilisateur authentifie : pose de l'entreprise courante et refus des entreprises
 * absentes ou reservees (sans base de donnees, sans Spring).
 */
class JwtUtilisateurConverterTest {

    private static final UUID UTILISATEUR = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ENTREPRISE = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final UtilisateurRepository repository = mock(UtilisateurRepository.class);
    private final JwtUtilisateurConverter converter = new JwtUtilisateurConverter(repository);

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void chargeLUtilisateurEnModeRacinePuisPoseSonEntreprise() {
        UUID[] contexteAuChargement = new UUID[1];
        when(repository.findById(UTILISATEUR)).thenAnswer(appel -> {
            contexteAuChargement[0] = ContexteEntreprise.courante();
            return Optional.of(utilisateur(ENTREPRISE));
        });

        AbstractAuthenticationToken jeton = converter.convert(jwt());

        assertThat(contexteAuChargement[0]).isEqualTo(ContexteEntreprise.RACINE);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ENTREPRISE);
        assertThat(jeton.getName()).isEqualTo(UTILISATEUR.toString());
        assertThat(jeton.getAuthorities()).extracting(a -> a.getAuthority()).containsExactly("ROLE_EMPLOYE");
    }

    @Test
    void refuseUnUtilisateurSansEntreprise() {
        verifierRefus(null);
    }

    @Test
    void refuseLEntrepriseFermee() {
        verifierRefus(ContexteEntreprise.FERME);
    }

    @Test
    void refuseLEntrepriseRacine() {
        verifierRefus(ContexteEntreprise.RACINE);
    }

    @Test
    void refuseUnUtilisateurInconnu() {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> converter.convert(jwt())).isInstanceOf(InvalidBearerTokenException.class);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    private void verifierRefus(UUID entrepriseId) {
        when(repository.findById(UTILISATEUR)).thenReturn(Optional.of(utilisateur(entrepriseId)));
        assertThatThrownBy(() -> converter.convert(jwt()))
                .isInstanceOf(InvalidBearerTokenException.class);
        // (Spring Security 7 remplace le message par « Invalid token » : seul le type est verifie)
        // le contexte n'a pas ete pose
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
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

    private static Jwt jwt() {
        return Jwt.withTokenValue("jeton-de-test")
                .header("alg", "HS256")
                .subject(UTILISATEUR.toString())
                .claim(JwtService.CLAIM_VERSION, 0)
                .build();
    }
}
