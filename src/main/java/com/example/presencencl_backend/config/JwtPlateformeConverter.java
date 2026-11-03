package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.repository.ComptePlateformeRepository;
import com.example.presencencl_backend.service.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Transforme un jeton plateforme valide en compte proprietaire authentifie (ROLE_PLATEFORME), en reverifiant le
 * compte en base a chaque requete : compte desactive, deconnexion ou changement de mot de passe invalident
 * immediatement les jetons emis avant (claim {@value JwtService#CLAIM_VERSION}).
 * <p>
 * Le contexte d'entreprise reste FERME : la console ne lit les donnees d'une entreprise qu'explicitement,
 * entreprise par entreprise (ContexteEntreprise.executerPour).
 */
@Component
@RequiredArgsConstructor
public class JwtPlateformeConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    public static final String ROLE_PLATEFORME = "ROLE_PLATEFORME";

    private final ComptePlateformeRepository comptePlateformeRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID compteId;
        try {
            compteId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Sujet du jeton invalide");
        }
        ComptePlateforme compte = comptePlateformeRepository.findById(compteId)
                .orElseThrow(() -> new InvalidBearerTokenException("Compte inconnu"));
        Number version = jwt.getClaim(JwtService.CLAIM_VERSION);
        if (!compte.isActif() || version == null || version.intValue() != compte.getVersionJeton()) {
            throw new InvalidBearerTokenException("Session révoquée");
        }
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(ROLE_PLATEFORME)),
                compte.getId().toString());
    }
}
