package com.example.presencencl_backend.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;

/**
 * JWT signes en HMAC-SHA256 avec un secret fourni par la variable d'environnement JWT_SECRET.
 * <p>
 * Les QR de pointage utilisent une cle derivee de ce secret (HMAC-SHA256 du secret sur un libelle fixe) :
 * aucune variable d'environnement supplementaire, et les deux familles de jetons sont incompatibles entre elles.
 */
@Configuration
public class JwtConfig {

    /** Audience obligatoire d'un QR de pointage. */
    public static final String AUDIENCE_QR = "presencencl-qr";

    /** Libelle de derivation de la cle des QR (changer la version invalide tous les QR emis). */
    static final String DERIVATION_CLE_QR = "presencencl:qr-pointage:v1";

    /** Audience obligatoire d'un jeton de la console du proprietaire de la plateforme. */
    public static final String AUDIENCE_PLATEFORME = "presencencl-plateforme";

    /** Libelle de derivation de la cle des jetons plateforme (changer la version invalide tous ces jetons). */
    static final String DERIVATION_CLE_PLATEFORME = "presencencl:plateforme:v1";

    /** Tolerance d'horloge sur l'expiration d'un QR (un QR ne vit que 45 secondes). */
    static final Duration TOLERANCE_HORLOGE_QR = Duration.ofSeconds(5);

    private static final String ALGORITHME = "HmacSHA256";
    private static final int TAILLE_MIN_SECRET_OCTETS = 32;

    /**
     * Le secret est utilise tel quel (texte brut). HS256 exige une cle d'au moins 256 bits,
     * soit 32 caracteres minimum : en dessous, la signature des jetons serait refusee.
     */
    @Bean
    public SecretKey cleJwt(SecuriteProperties props) {
        String secret = props.jwtSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET n'est pas défini");
        }

        byte[] octets = secret.trim().getBytes(StandardCharsets.UTF_8);
        if (octets.length < TAILLE_MIN_SECRET_OCTETS) {
            throw new IllegalStateException("JWT_SECRET doit contenir au moins " + TAILLE_MIN_SECRET_OCTETS
                    + " caractères (actuellement " + octets.length + ")");
        }
        return new SecretKeySpec(octets, ALGORITHME);
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey cleJwt) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(cleJwt));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey cleJwt, SecuriteProperties props) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(cleJwt)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // verifie la signature, l'expiration et l'emetteur
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.jwtEmetteur()));
        return decoder;
    }

    /**
     * Codec des QR : cle derivee, emetteur, audience {@value #AUDIENCE_QR} et expiration obligatoires.
     * Pas un bean JwtDecoder (voir {@link CodecQrPointage}).
     */
    @Bean
    public CodecQrPointage codecQrPointage(SecretKey cleJwt, SecuriteProperties props) {
        SecretKey cleQr = deriver(cleJwt, DERIVATION_CLE_QR);
        NimbusJwtDecoder decodeur = NimbusJwtDecoder.withSecretKey(cleQr)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator horodatage = new JwtTimestampValidator(TOLERANCE_HORLOGE_QR);
        horodatage.setAllowEmptyExpiryClaim(false);
        decodeur.setJwtValidator(JwtValidators.createDefaultWithValidators(
                new JwtIssuerValidator(props.jwtEmetteur()),
                new JwtAudienceValidator(AUDIENCE_QR),
                horodatage));
        return new CodecQrPointage(new NimbusJwtEncoder(new ImmutableSecret<>(cleQr)), decodeur);
    }

    /**
     * Codec des jetons de la console plateforme : cle derivee, emetteur, audience {@value #AUDIENCE_PLATEFORME} et
     * expiration obligatoires. Pas un bean JwtDecoder (voir {@link CodecJwtPlateforme}).
     */
    @Bean
    public CodecJwtPlateforme codecJwtPlateforme(SecretKey cleJwt, SecuriteProperties props) {
        SecretKey clePlateforme = deriver(cleJwt, DERIVATION_CLE_PLATEFORME);
        NimbusJwtDecoder decodeur = NimbusJwtDecoder.withSecretKey(clePlateforme)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator horodatage = new JwtTimestampValidator();
        horodatage.setAllowEmptyExpiryClaim(false);
        decodeur.setJwtValidator(JwtValidators.createDefaultWithValidators(
                new JwtIssuerValidator(props.jwtEmetteur()),
                new JwtAudienceValidator(AUDIENCE_PLATEFORME),
                horodatage));
        return new CodecJwtPlateforme(new NimbusJwtEncoder(new ImmutableSecret<>(clePlateforme)), decodeur);
    }

    /** Cle derivee = HMAC-SHA256(cle, libelle) : 256 bits, impossible a relier a la cle d'origine sans le secret. */
    static SecretKey deriver(SecretKey cle, String libelle) {
        try {
            Mac mac = Mac.getInstance(ALGORITHME);
            mac.init(cle);
            return new SecretKeySpec(mac.doFinal(libelle.getBytes(StandardCharsets.UTF_8)), ALGORITHME);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Impossible de dériver la clé des QR de pointage", e);
        }
    }
}
