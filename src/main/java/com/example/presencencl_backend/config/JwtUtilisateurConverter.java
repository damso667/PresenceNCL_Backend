package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Transforme un JWT valide en utilisateur authentifie, en reverifiant l'etat du compte en base a chaque requete :
 * un compte desactive, un mot de passe change ou un appareil reinitialise invalide immediatement les jetons emis avant.
 */
@Component
@RequiredArgsConstructor
public class JwtUtilisateurConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    /** Autorite unique donnee tant que le mot de passe temporaire n'a pas ete change. */
    public static final String AUTORITE_MDP_A_CHANGER = "MOT_DE_PASSE_A_CHANGER";

    private final UtilisateurRepository utilisateurRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Utilisateur utilisateur = utilisateurRepository.findById(lireId(jwt))
                .orElseThrow(() -> new InvalidBearerTokenException("Utilisateur inconnu"));

        Number version = jwt.getClaim(JwtService.CLAIM_VERSION);
        boolean sessionValide = utilisateur.isActif()
                && version != null
                && version.intValue() == utilisateur.getVersionJeton()
                && appareilCoherent(jwt.getClaimAsString(JwtService.CLAIM_APPAREIL), utilisateur);
        if (!sessionValide) {
            throw new InvalidBearerTokenException("Session révoquée");
        }

        List<GrantedAuthority> autorites = utilisateur.isDoitChangerMdp()
                ? List.of(new SimpleGrantedAuthority(AUTORITE_MDP_A_CHANGER))
                : List.of(new SimpleGrantedAuthority("ROLE_" + utilisateur.getRole().name()));
        return new JwtAuthenticationToken(jwt, autorites, utilisateur.getId().toString());
    }

    private static UUID lireId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Sujet du jeton invalide");
        }
    }

    /** Un jeton emis pour un telephone n'est valable que si ce telephone est toujours lie au compte. */
    private static boolean appareilCoherent(String appareilDuJeton, Utilisateur utilisateur) {
        return appareilDuJeton == null || Objects.equals(appareilDuJeton, utilisateur.getAppareilId());
    }
}
