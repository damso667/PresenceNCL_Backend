package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.CodecJwtPlateforme;
import com.example.presencencl_backend.config.JwtConfig;
import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.entity.ComptePlateforme;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Emission des jetons de la console du proprietaire de la plateforme (cle derivee, audience dediee, 1 heure).
 * Pas de refresh token : le proprietaire se reconnecte a l'expiration.
 */
@Service
@RequiredArgsConstructor
public class JwtPlateformeService {

    public static final Duration DUREE_JETON = Duration.ofHours(1);

    private final CodecJwtPlateforme codec;
    private final SecuriteProperties props;

    public String generer(ComptePlateforme compte) {
        Instant maintenant = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.jwtEmetteur())
                .audience(List.of(JwtConfig.AUDIENCE_PLATEFORME))
                .subject(compte.getId().toString())
                .issuedAt(maintenant)
                .expiresAt(maintenant.plus(DUREE_JETON))
                .id(UUID.randomUUID().toString())
                .claim(JwtService.CLAIM_VERSION, compte.getVersionJeton())
                .build();
        JwsHeader entete = JwsHeader.with(MacAlgorithm.HS256).build();
        return codec.encodeur().encode(JwtEncoderParameters.from(entete, claims)).getTokenValue();
    }
}
