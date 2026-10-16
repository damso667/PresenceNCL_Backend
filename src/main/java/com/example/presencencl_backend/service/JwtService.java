package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.entity.Utilisateur;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Emission des access tokens (JWT courts, 15 min par defaut).
 */
@Service
@RequiredArgsConstructor
public class JwtService {

    public static final String CLAIM_ROLE = "role";
    /** Version de session de l'utilisateur : doit correspondre a utilisateur.version_jeton. */
    public static final String CLAIM_VERSION = "ver";
    /** Telephone pour lequel le jeton a ete emis (absent pour l'espace admin web). */
    public static final String CLAIM_APPAREIL = "dev";

    private final JwtEncoder jwtEncoder;
    private final SecuriteProperties props;

    public String generer(Utilisateur utilisateur, String appareilId) {
        Instant maintenant = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(props.jwtEmetteur())
                .subject(utilisateur.getId().toString())
                .issuedAt(maintenant)
                .expiresAt(maintenant.plus(props.dureeAccessToken()))
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_ROLE, utilisateur.getRole().name())
                .claim(CLAIM_VERSION, utilisateur.getVersionJeton());
        if (appareilId != null) {
            claims.claim(CLAIM_APPAREIL, appareilId);
        }
        JwsHeader entete = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(entete, claims.build())).getTokenValue();
    }
}
