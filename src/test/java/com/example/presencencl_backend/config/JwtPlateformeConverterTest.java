package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.repository.ComptePlateformeRepository;
import com.example.presencencl_backend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Le compte plateforme est recharge a chaque requete : version de session et etat actif reverifies ; le contexte
 * d'entreprise reste ferme.
 */
class JwtPlateformeConverterTest {

    private static final UUID COMPTE = UUID.fromString("33333333-3333-3333-3333-333333333333");

    private final ComptePlateformeRepository repository = mock(ComptePlateformeRepository.class);
    private final JwtPlateformeConverter converter = new JwtPlateformeConverter(repository);

    @Test
    void accordeUniquementLeRolePlateformeEtLaisseLeContexteFerme() {
        when(repository.findById(COMPTE)).thenReturn(Optional.of(compte(true, 2)));

        AbstractAuthenticationToken auth = converter.convert(jwt(COMPTE.toString(), 2));

        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly(JwtPlateformeConverter.ROLE_PLATEFORME);
        assertThat(auth.getName()).isEqualTo(COMPTE.toString());
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void refuseUneVersionPerimee() {
        when(repository.findById(COMPTE)).thenReturn(Optional.of(compte(true, 3)));
        assertThatThrownBy(() -> converter.convert(jwt(COMPTE.toString(), 2)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void refuseUnCompteDesactive() {
        when(repository.findById(COMPTE)).thenReturn(Optional.of(compte(false, 0)));
        assertThatThrownBy(() -> converter.convert(jwt(COMPTE.toString(), 0)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void refuseUnCompteInconnuOuUnSujetInvalide() {
        when(repository.findById(COMPTE)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> converter.convert(jwt(COMPTE.toString(), 0)))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() -> converter.convert(jwt("pas-un-uuid", 0)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    private static Jwt jwt(String sujet, int version) {
        return Jwt.withTokenValue("jeton")
                .header("alg", "HS256")
                .subject(sujet)
                .claim(JwtService.CLAIM_VERSION, version)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
    }

    private static ComptePlateforme compte(boolean actif, int version) {
        ComptePlateforme compte = new ComptePlateforme();
        ReflectionTestUtils.setField(compte, "id", COMPTE);
        compte.setActif(actif);
        compte.setVersionJeton(version);
        return compte;
    }
}
