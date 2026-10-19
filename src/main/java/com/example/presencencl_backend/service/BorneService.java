package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.pointage.QrBorneResponse;
import com.example.presencencl_backend.enumerate.ActionAudit;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service @RequiredArgsConstructor
/** Émet et vérifie les QR temporaires utilisés comme preuve de présence à la borne. */
public class BorneService {
    public static final String CLAIM_USAGE = "usage";
    public static final String USAGE_POINTAGE = "POINTAGE_QR";
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final SecuriteProperties properties;
    private final AuditService audit;

    /** Crée un jeton signé valable 45 secondes et journalise son émission.
     * @param borneId compte de borne ayant demandé le QR
     * @return jeton à afficher et ses instants d’émission et d’expiration
     */
    public QrBorneResponse generer(UUID borneId) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(45);
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer(properties.jwtEmetteur()).subject("borne")
                        .issuedAt(now).expiresAt(expiry).id(UUID.randomUUID().toString())
                        .claim(CLAIM_USAGE, USAGE_POINTAGE).build())).getTokenValue();
        audit.enregistrer(ActionAudit.QR_BORNE_EMIS, borneId, null, "validité 45 secondes");
        return new QrBorneResponse(token, now, expiry);
    }

    /** Vérifie signature, expiration et usage du jeton avant un pointage.
     * @param token contenu lu par l’application mobile
     * @return identifiant unique du QR, utilisé pour empêcher sa réutilisation
     */
    public String verifier(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            if (!USAGE_POINTAGE.equals(jwt.getClaimAsString(CLAIM_USAGE)) || jwt.getId() == null
                    || !"borne".equals(jwt.getSubject())) throw new JwtException("Usage QR incorrect");
            return jwt.getId();
        } catch (JwtException | IllegalArgumentException e) {
            throw new com.example.presencencl_backend.exception.ApiException(
                    com.example.presencencl_backend.enumerate.CodeErreur.QR_INVALIDE);
        }
    }
}
