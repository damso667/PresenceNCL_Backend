package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.CodecQrPointage;
import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.config.JwtConfig;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static com.example.presencencl_backend.service.JwtServiceTest.PROPS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * QR de pointage : cle derivee (incompatible avec les access tokens), entreprise et borne obligatoires,
 * expiration avec 5 s de tolerance (sans base de donnees, sans Spring ; secret de test factice).
 */
class BorneServiceTest {

    private static final UUID ENTREPRISE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID BORNE = UUID.fromString("66666666-6666-6666-6666-666666666666");
    private static final UUID AUTRE_ENTREPRISE = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID EMPLOYE = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final JwtConfig config = new JwtConfig();
    private final SecretKey cle = config.cleJwt(PROPS);
    private final JwtDecoder decodeurAccessTokens = config.jwtDecoder(cle, PROPS);
    private final CodecQrPointage codec = config.codecQrPointage(cle, PROPS);
    private final AuditService audit = mock(AuditService.class);
    private final BorneService service = new BorneService(codec, PROPS, audit);

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void leQrPorteLEntrepriseEtLaBorneEtSeVerifie() {
        String qr = ContexteEntreprise.executerPour(ENTREPRISE, () -> service.generer(BORNE)).token();

        BorneService.QrVerifie verifie = service.verifier(qr);

        assertThat(verifie.entrepriseId()).isEqualTo(ENTREPRISE);
        assertThat(verifie.borneId()).isEqualTo(BORNE);
        assertThat(verifie.jti()).isNotBlank();
        // l'emission d'un QR n'est plus journalisee (environ 2 000 lignes par jour et par borne)
        verify(audit, never()).enregistrer(any(), any(), any(), any());
    }

    @Test
    void unQrDeLEntrepriseCouranteEstAccepteSansAudit() {
        String qr = ContexteEntreprise.executerPour(ENTREPRISE, () -> service.generer(BORNE)).token();

        BorneService.QrVerifie verifie = ContexteEntreprise.executerPour(ENTREPRISE,
                () -> service.verifierPourEntrepriseCourante(qr, EMPLOYE));

        assertThat(verifie.entrepriseId()).isEqualTo(ENTREPRISE);
        verify(audit, never()).enregistrer(eq(ActionAudit.POINTAGE_REFUSE), any(), any(), any());
    }

    @Test
    void unQrDUneAutreEntrepriseEstJournaliseHorsTransactionPuisRefuse() {
        String qr = ContexteEntreprise.executerPour(ENTREPRISE, () -> service.generer(BORNE)).token();
        boolean[] transactionOuverte = new boolean[1];
        doAnswer(appel -> {
            transactionOuverte[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return null;
        }).when(audit).enregistrer(eq(ActionAudit.POINTAGE_REFUSE), any(), any(), any());

        assertThatThrownBy(() -> ContexteEntreprise.executerPour(AUTRE_ENTREPRISE,
                () -> service.verifierPourEntrepriseCourante(qr, EMPLOYE)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.QR_INVALIDE));

        verify(audit).enregistrer(eq(ActionAudit.POINTAGE_REFUSE), eq(EMPLOYE), eq(EMPLOYE), anyString());
        assertThat(transactionOuverte[0]).as("aucune transaction englobante pendant l'audit du refus").isFalse();
    }

    @Test
    void sansEntrepriseCouranteAucunQrNEstEmis() {
        assertThatThrownBy(() -> service.generer(BORNE)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ContexteEntreprise.enModeRacine(() -> service.generer(BORNE)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void unQrEstRejeteParLeDecodeurDesAccessTokens() {
        String qr = ContexteEntreprise.executerPour(ENTREPRISE, () -> service.generer(BORNE)).token();

        assertThatThrownBy(() -> decodeurAccessTokens.decode(qr)).isInstanceOf(JwtException.class);
    }

    @Test
    void unAccessTokenEstRejeteCommeQr() {
        String accessToken = new JwtService(config.jwtEncoder(cle), PROPS)
                .generer(JwtServiceTest.utilisateur(ENTREPRISE), null);

        verifierQrInvalide(accessToken);
    }

    @Test
    void unQrSigneAvecLaCleDesAccessTokensEstRejete() {
        // contenu de QR parfait, mais signe avec la cle principale au lieu de la cle derivee
        Instant maintenant = Instant.now();
        String qr = config.jwtEncoder(cle).encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                claimsValides(maintenant).build())).getTokenValue();

        verifierQrInvalide(qr);
    }

    @Test
    void qrSansEntrepriseOuSansBorneEstInvalide() {
        verifierQrInvalide(qr(c -> c.claims(claims -> claims.remove(BorneService.CLAIM_ENTREPRISE))));
        verifierQrInvalide(qr(c -> c.claims(claims -> claims.remove(BorneService.CLAIM_BORNE))));
        verifierQrInvalide(qr(c -> c.claim(BorneService.CLAIM_ENTREPRISE, "pas-un-uuid")));
        verifierQrInvalide(qr(c -> c.claim(BorneService.CLAIM_ENTREPRISE, ContexteEntreprise.RACINE.toString())));
    }

    @Test
    void qrSansAudienceOuSansUsageEstInvalide() {
        verifierQrInvalide(qr(c -> c.claims(claims -> claims.remove("aud"))));
        verifierQrInvalide(qr(c -> c.audience(List.of("autre-audience"))));
        verifierQrInvalide(qr(c -> c.claims(claims -> claims.remove(BorneService.CLAIM_USAGE))));
        verifierQrInvalide(qr(c -> c.claims(claims -> claims.remove("exp"))));
    }

    @Test
    void qrExpireEstInvalide() {
        Instant maintenant = Instant.now();
        verifierQrInvalide(qr(c -> c.issuedAt(maintenant.minusSeconds(60)).expiresAt(maintenant.minusSeconds(10))));
    }

    @Test
    void qrExpireDepuisMoinsDeCinqSecondesResteValide() {
        Instant maintenant = Instant.now();
        String qr = qr(c -> c.issuedAt(maintenant.minusSeconds(45)).expiresAt(maintenant.minusSeconds(1)));

        assertThat(service.verifier(qr).entrepriseId()).isEqualTo(ENTREPRISE);
    }

    // ------------------------------------------------------------------ outils

    private void verifierQrInvalide(String jeton) {
        assertThatThrownBy(() -> service.verifier(jeton))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.QR_INVALIDE));
    }

    /** QR signe avec la cle des QR, a partir d'un contenu valide modifie. */
    private String qr(UnaryOperator<JwtClaimsSet.Builder> modification) {
        JwtClaimsSet claims = modification.apply(claimsValides(Instant.now())).build();
        return codec.encodeur().encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static JwtClaimsSet.Builder claimsValides(Instant maintenant) {
        return JwtClaimsSet.builder()
                .issuer(PROPS.jwtEmetteur())
                .subject("borne")
                .audience(List.of(JwtConfig.AUDIENCE_QR))
                .issuedAt(maintenant)
                .expiresAt(maintenant.plusSeconds(45))
                .id(UUID.randomUUID().toString())
                .claim(BorneService.CLAIM_USAGE, BorneService.USAGE_POINTAGE)
                .claim(BorneService.CLAIM_ENTREPRISE, ENTREPRISE.toString())
                .claim(BorneService.CLAIM_BORNE, BORNE.toString());
    }
}
