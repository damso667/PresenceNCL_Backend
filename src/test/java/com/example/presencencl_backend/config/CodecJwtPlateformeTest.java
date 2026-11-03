package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.service.JwtPlateformeService;
import com.example.presencencl_backend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les jetons de la console plateforme, les access tokens des entreprises et les QR ne sont jamais interchangeables
 * (cles derivees differentes + audiences dediees). Sans Spring ni base ; secret de test factice.
 */
class CodecJwtPlateformeTest {

    private static final SecuriteProperties PROPS = new SecuriteProperties(
            "secret-de-test-unitaire-factice-0123456789", "presencencl-test", Duration.ofMinutes(15),
            Duration.ofDays(30), Duration.ofHours(12), 5, Duration.ofMinutes(15), List.of(), false);

    private static final UUID COMPTE = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID UTILISATEUR = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ENTREPRISE = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final JwtConfig config = new JwtConfig();
    private final SecretKey cle = config.cleJwt(PROPS);
    private final JwtDecoder decodeurAccessToken = config.jwtDecoder(cle, PROPS);
    private final CodecQrPointage codecQr = config.codecQrPointage(cle, PROPS);
    private final CodecJwtPlateforme codecPlateforme = config.codecJwtPlateforme(cle, PROPS);
    private final JwtPlateformeService jwtPlateformeService = new JwtPlateformeService(codecPlateforme, PROPS);
    private final JwtService jwtService = new JwtService(config.jwtEncoder(cle), PROPS);

    @Test
    void leJetonPlateformePorteLeCompteLaVersionLAudienceEtUneExpirationDUneHeure() {
        Jwt jwt = codecPlateforme.decodeur().decode(jwtPlateformeService.generer(compte(4)));

        assertThat(jwt.getSubject()).isEqualTo(COMPTE.toString());
        assertThat(((Number) jwt.getClaim(JwtService.CLAIM_VERSION)).intValue()).isEqualTo(4);
        assertThat(jwt.getAudience()).containsExactly(JwtConfig.AUDIENCE_PLATEFORME);
        assertThat(jwt.getClaimAsString(JwtService.CLAIM_ENTREPRISE)).as("aucune entreprise").isNull();
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void unJetonPlateformeEstRefuseCommeAccessTokenEtCommeQr() {
        String jeton = jwtPlateformeService.generer(compte(0));

        assertThatThrownBy(() -> decodeurAccessToken.decode(jeton)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> codecQr.decodeur().decode(jeton)).isInstanceOf(JwtException.class);
    }

    @Test
    void unAccessTokenDEntrepriseEstRefuseParLaConsole() {
        String accessToken = jwtService.generer(utilisateur(), null);
        assertThat(decodeurAccessToken.decode(accessToken).getSubject()).as("témoin").isEqualTo(UTILISATEUR.toString());

        assertThatThrownBy(() -> codecPlateforme.decodeur().decode(accessToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void unQrEstRefuseParLaConsole() {
        Instant maintenant = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(PROPS.jwtEmetteur())
                .audience(List.of(JwtConfig.AUDIENCE_QR))
                .subject(COMPTE.toString())
                .issuedAt(maintenant)
                .expiresAt(maintenant.plusSeconds(45))
                .build();
        String qr = codecQr.encodeur().encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        assertThatThrownBy(() -> codecPlateforme.decodeur().decode(qr)).isInstanceOf(JwtException.class);
    }

    @Test
    void laBonneCleNeSuffitPasSansLAudienceNiLExpiration() {
        Instant maintenant = Instant.now();
        JwtClaimsSet sansAudience = JwtClaimsSet.builder()
                .issuer(PROPS.jwtEmetteur()).subject(COMPTE.toString())
                .issuedAt(maintenant).expiresAt(maintenant.plusSeconds(600)).build();
        JwtClaimsSet sansExpiration = JwtClaimsSet.builder()
                .issuer(PROPS.jwtEmetteur()).audience(List.of(JwtConfig.AUDIENCE_PLATEFORME))
                .subject(COMPTE.toString()).issuedAt(maintenant).build();

        assertThatThrownBy(() -> codecPlateforme.decodeur().decode(signerPlateforme(sansAudience)))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> codecPlateforme.decodeur().decode(signerPlateforme(sansExpiration)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void laClePlateformeEstDistincteDesAutres() {
        SecretKey clePlateforme = JwtConfig.deriver(cle, JwtConfig.DERIVATION_CLE_PLATEFORME);
        SecretKey cleQr = JwtConfig.deriver(cle, JwtConfig.DERIVATION_CLE_QR);
        assertThat(clePlateforme.getEncoded()).isNotEqualTo(cle.getEncoded()).isNotEqualTo(cleQr.getEncoded());
    }

    private String signerPlateforme(JwtClaimsSet claims) {
        return codecPlateforme.encodeur()
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static ComptePlateforme compte(int version) {
        ComptePlateforme compte = new ComptePlateforme();
        ReflectionTestUtils.setField(compte, "id", COMPTE);
        compte.setVersionJeton(version);
        return compte;
    }

    private static Utilisateur utilisateur() {
        Utilisateur u = new Utilisateur();
        ReflectionTestUtils.setField(u, "id", UTILISATEUR);
        ReflectionTestUtils.setField(u, "entrepriseId", ENTREPRISE);
        u.setRole(Role.ADMIN);
        return u;
    }
}
