package com.example.presencencl_backend.service;

import com.example.presencencl_backend.entity.RefreshToken;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Refresh tokens opaques a usage unique (rotation). Seul leur hash SHA-256 est stocke en base.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;

    public record JetonGenere(String valeur, Instant expireLe) {
    }

    public JetonGenere creer(Utilisateur utilisateur, String appareilId, UUID famille, Duration duree) {
        byte[] octets = new byte[32];
        ALEATOIRE.nextBytes(octets);
        String valeur = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);

        RefreshToken jeton = new RefreshToken();
        jeton.setUtilisateur(utilisateur);
        jeton.setHashJeton(hacher(valeur));
        jeton.setFamille(famille);
        jeton.setAppareilId(appareilId);
        jeton.setExpireLe(Instant.now().plus(duree));
        refreshTokenRepository.save(jeton);
        return new JetonGenere(valeur, jeton.getExpireLe());
    }

    /** Recherche avec verrou en ecriture (a appeler dans une transaction). */
    public Optional<RefreshToken> trouverPourMiseAJour(String valeur) {
        return refreshTokenRepository.findByHashJeton(hacher(valeur));
    }

    public void revoquerFamille(UUID famille) {
        refreshTokenRepository.revoquerFamille(famille, Instant.now());
    }

    public void revoquerTout(UUID utilisateurId) {
        refreshTokenRepository.revoquerToutPourUtilisateur(utilisateurId, Instant.now());
    }

    static String hacher(String valeur) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(valeur.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
