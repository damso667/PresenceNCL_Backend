package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.CodecQrPointage;
import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.config.JwtConfig;
import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.pointage.QrBorneResponse;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service @RequiredArgsConstructor
/** Émet et vérifie les QR temporaires utilisés comme preuve de présence à la borne. */
public class BorneService {
    public static final String CLAIM_USAGE = "usage";
    public static final String USAGE_POINTAGE = "POINTAGE_QR";
    /** Entreprise de la borne qui a émis le QR : un QR n'est valable que pour les employés de cette entreprise. */
    public static final String CLAIM_ENTREPRISE = "ent";
    /** Compte de la borne qui a émis le QR. */
    public static final String CLAIM_BORNE = "brn";
    private final CodecQrPointage codec;
    private final SecuriteProperties properties;
    private final AuditService audit;

    /** Contenu vérifié d'un QR de pointage. */
    public record QrVerifie(String jti, UUID entrepriseId, UUID borneId) {}

    /** Crée un jeton signé valable 45 secondes, lié à l'entreprise courante. L'émission n'est pas journalisée
     * (environ 2 000 lignes par jour et par borne) : seul le pointage qui utilise le QR est tracé.
     * QR_BORNE_EMIS reste dans ActionAudit pour les lignes historiques (purgées par RetentionJournalAudit).
     * @param borneId compte de borne ayant demandé le QR
     * @return jeton à afficher et ses instants d’émission et d’expiration
     */
    public QrBorneResponse generer(UUID borneId) {
        UUID entrepriseId = ContexteEntreprise.exiger();
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(45);
        String token = codec.encodeur().encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer(properties.jwtEmetteur()).subject("borne")
                        .audience(List.of(JwtConfig.AUDIENCE_QR))
                        .issuedAt(now).expiresAt(expiry).id(UUID.randomUUID().toString())
                        .claim(CLAIM_USAGE, USAGE_POINTAGE)
                        .claim(CLAIM_ENTREPRISE, entrepriseId.toString())
                        .claim(CLAIM_BORNE, borneId.toString()).build())).getTokenValue();
        return new QrBorneResponse(token, now, expiry);
    }

    /** Vérifie le QR puis exige qu’il ait été émis par une borne de l’entreprise courante (celle de l’employé).
     * À appeler HORS transaction (classe non transactionnelle) : le refus est journalisé par AuditService dans sa
     * propre transaction courte, sans en suspendre une autre (pas de seconde connexion du pool tenue en parallèle).
     * @param token contenu lu par l’application mobile
     * @param employeId employé authentifié, tracé en cas de refus
     * @return QR vérifié, appartenant à l’entreprise courante
     */
    public QrVerifie verifierPourEntrepriseCourante(String token, UUID employeId) {
        QrVerifie qr = verifier(token);
        if (!qr.entrepriseId().equals(ContexteEntreprise.exiger())) {
            audit.enregistrer(ActionAudit.POINTAGE_REFUSE, employeId, employeId,
                    "QR émis par une borne d'une autre entreprise");
            throw new ApiException(CodeErreur.QR_INVALIDE);
        }
        return qr;
    }

    /** Vérifie signature (clé des QR), audience, expiration, usage, entreprise et borne du jeton avant un pointage.
     * @param token contenu lu par l’application mobile
     * @return identifiant unique du QR (anti-réutilisation), entreprise et borne émettrices
     */
    public QrVerifie verifier(String token) {
        try {
            Jwt jwt = codec.decodeur().decode(token);
            if (!USAGE_POINTAGE.equals(jwt.getClaimAsString(CLAIM_USAGE)) || jwt.getId() == null
                    || !"borne".equals(jwt.getSubject())) throw new JwtException("Usage QR incorrect");
            UUID entrepriseId = UUID.fromString(exiger(jwt, CLAIM_ENTREPRISE));
            UUID borneId = UUID.fromString(exiger(jwt, CLAIM_BORNE));
            if (!ContexteEntreprise.estEntrepriseReelle(entrepriseId)) throw new JwtException("Entreprise du QR invalide");
            return new QrVerifie(jwt.getId(), entrepriseId, borneId);
        } catch (JwtException | IllegalArgumentException e) {
            throw new ApiException(CodeErreur.QR_INVALIDE);
        }
    }

    private static String exiger(Jwt jwt, String claim) {
        String valeur = jwt.getClaimAsString(claim);
        if (valeur == null) throw new JwtException("Claim " + claim + " absent");
        return valeur;
    }
}
