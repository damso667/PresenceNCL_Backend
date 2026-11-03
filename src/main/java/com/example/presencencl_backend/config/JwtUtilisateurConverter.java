package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.exception.EntrepriseSuspendueException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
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
import java.util.Optional;
import java.util.UUID;

/**
 * Transforme un JWT valide en utilisateur authentifie, en reverifiant l'etat du compte en base a chaque requete :
 * un compte desactive, un mot de passe change ou un appareil reinitialise invalide immediatement les jetons emis avant.
 * <p>
 * L'utilisateur est charge DANS l'entreprise du jeton (claim {@value JwtService#CLAIM_ENTREPRISE}, filtre
 * {@code @TenantId}) : un jeton qui annonce l'entreprise A ne peut jamais ouvrir une session sur un compte de B.
 * Un jeton sans entreprise est refuse (401) : depuis le module 2a-1, tous les jetons emis la portent.
 * <p>
 * Ces appels ne doivent pas etre faits dans une transaction ouverte (ContexteEntreprise le refuse) : le filtre de
 * securite s'execute hors transaction.
 */
@Component
@RequiredArgsConstructor
public class JwtUtilisateurConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    /** Autorite unique donnee tant que le mot de passe temporaire n'a pas ete change. */
    public static final String AUTORITE_MDP_A_CHANGER = "MOT_DE_PASSE_A_CHANGER";

    private final UtilisateurRepository utilisateurRepository;
    private final EntrepriseRepository entrepriseRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID utilisateurId = lireId(jwt);
        Utilisateur utilisateur = charger(jwt, utilisateurId)
                .orElseThrow(() -> new InvalidBearerTokenException("Utilisateur inconnu"));
        UUID entrepriseId = utilisateur.getEntrepriseId();

        Number version = jwt.getClaim(JwtService.CLAIM_VERSION);
        boolean sessionValide = utilisateur.isActif()
                && version != null
                && version.intValue() == utilisateur.getVersionJeton()
                && appareilCoherent(jwt.getClaimAsString(JwtService.CLAIM_APPAREIL), utilisateur);
        if (!sessionValide || !ContexteEntreprise.estEntrepriseReelle(entrepriseId)) {
            throw new InvalidBearerTokenException("Session révoquée");
        }

        Entreprise entreprise = ContexteEntreprise.executerPour(entrepriseId, () -> entrepriseRepository.findById(entrepriseId))
                .orElseThrow(() -> new InvalidBearerTokenException("Entreprise inconnue"));
        if (entreprise.getStatut() != StatutEntreprise.ACTIVE) {
            throw new EntrepriseSuspendueException();
        }
        ContexteEntreprise.definir(entrepriseId);

        List<GrantedAuthority> autorites = utilisateur.isDoitChangerMdp()
                ? List.of(new SimpleGrantedAuthority(AUTORITE_MDP_A_CHANGER))
                : List.of(new SimpleGrantedAuthority("ROLE_" + utilisateur.getRole().name()));
        return new JwtAuthenticationToken(jwt, autorites, utilisateur.getId().toString());
    }

    /** Chargement filtre sur l'entreprise du jeton (obligatoire), puis double verification de l'appartenance. */
    private Optional<Utilisateur> charger(Jwt jwt, UUID utilisateurId) {
        UUID entrepriseDuJeton = lireEntreprise(jwt);
        Optional<Utilisateur> utilisateur = ContexteEntreprise.executerPour(entrepriseDuJeton,
                () -> utilisateurRepository.findById(utilisateurId));
        if (utilisateur.isPresent() && !entrepriseDuJeton.equals(utilisateur.get().getEntrepriseId())) {
            throw new InvalidBearerTokenException("Entreprise du jeton incohérente");
        }
        return utilisateur;
    }

    private static UUID lireId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Sujet du jeton invalide");
        }
    }

    /** L'entreprise annoncee doit etre un UUID et une vraie entreprise (jamais FERME / RACINE). */
    private static UUID lireEntreprise(Jwt jwt) {
        UUID entrepriseId;
        try {
            entrepriseId = UUID.fromString(jwt.getClaimAsString(JwtService.CLAIM_ENTREPRISE));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Entreprise du jeton invalide");
        }
        if (!ContexteEntreprise.estEntrepriseReelle(entrepriseId)) {
            throw new InvalidBearerTokenException("Entreprise du jeton invalide");
        }
        return entrepriseId;
    }

    /** Un jeton emis pour un telephone n'est valable que si ce telephone est toujours lie au compte. */
    private static boolean appareilCoherent(String appareilDuJeton, Utilisateur utilisateur) {
        return appareilDuJeton == null || Objects.equals(appareilDuJeton, utilisateur.getAppareilId());
    }
}
