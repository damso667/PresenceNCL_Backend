package com.example.presencencl_backend.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * JWT signes en HMAC-SHA256 avec un secret fourni par la variable d'environnement JWT_SECRET.
 */
@Configuration
public class JwtConfig {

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
        return new SecretKeySpec(octets, "HmacSHA256");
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
}
