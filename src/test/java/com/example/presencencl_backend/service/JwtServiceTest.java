package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.config.JwtConfig;
import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Emission des access tokens : le jeton porte l'entreprise de l'utilisateur (claim « ent »), jamais une valeur
 * reservee (sans base de donnees, sans Spring ; secret de test factice).
 */
class JwtServiceTest {

    static final SecuriteProperties PROPS = new SecuriteProperties(
            "secret-de-test-unitaire-factice-0123456789", "presencencl-test", Duration.ofMinutes(15),
            Duration.ofDays(30), Duration.ofHours(12), 5, Duration.ofMinutes(15), List.of(), false);

    private static final UUID UTILISATEUR = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ENTREPRISE = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final JwtConfig config = new JwtConfig();
    private final SecretKey cle = config.cleJwt(PROPS);
    private final JwtDecoder decoder = config.jwtDecoder(cle, PROPS);
    private final JwtService service = new JwtService(config.jwtEncoder(cle), PROPS);

    @Test
    void leJetonPorteLEntrepriseDeLUtilisateur() {
        Jwt jwt = decoder.decode(service.generer(utilisateur(ENTREPRISE), "tel-1"));

        assertThat(jwt.getClaimAsString(JwtService.CLAIM_ENTREPRISE)).isEqualTo(ENTREPRISE.toString());
        assertThat(jwt.getSubject()).isEqualTo(UTILISATEUR.toString());
        assertThat(jwt.getClaimAsString(JwtService.CLAIM_APPAREIL)).isEqualTo("tel-1");
        assertThat(jwt.getClaimAsString(JwtService.CLAIM_ROLE)).isEqualTo("EMPLOYE");
        assertThat(jwt.getIssuedAt()).isNotNull();
        assertThat(jwt.getAudience()).as("un access token n'a pas l'audience des QR").isNullOrEmpty();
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

    private void verifierRefus(UUID entrepriseId) {
        assertThatThrownBy(() -> service.generer(utilisateur(entrepriseId), null))
                .isInstanceOf(IllegalStateException.class);
    }

    static Utilisateur utilisateur(UUID entrepriseId) {
        Utilisateur u = new Utilisateur();
        ReflectionTestUtils.setField(u, "id", UTILISATEUR);
        ReflectionTestUtils.setField(u, "entrepriseId", entrepriseId);
        u.setRole(Role.EMPLOYE);
        u.setVersionJeton(0);
        return u;
    }
}
