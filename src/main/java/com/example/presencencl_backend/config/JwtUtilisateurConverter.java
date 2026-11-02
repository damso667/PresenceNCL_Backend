package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.exception.EntrepriseSuspendueException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.time.Instant;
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
 * <p>
 * Transition (ancien APK / jetons emis avant le deploiement) : un jeton sans entreprise n'est accepte que s'il a
 * ete emis AVANT le demarrage de cette instance ; tout jeton emis depuis porte l'entreprise. Il est alors charge en
 * mode racine, comme avant le module 2. Ces jetons expirent d'eux-memes (15 min) et le rafraichissement en emet
 * de nouveaux avec l'entreprise.
 * <p>
 * Ces appels ne doivent pas etre faits dans une transaction ouverte (ContexteEntreprise le refuse) : le filtre de
 * securite s'execute hors transaction.
 */
@Component
public class JwtUtilisateurConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    /** Autorite unique donnee tant que le mot de passe temporaire n'a pas ete change. */
    public static final String AUTORITE_MDP_A_CHANGER = "MOT_DE_PASSE_A_CHANGER";

    private final UtilisateurRepository utilisateurRepository;
    private final EntrepriseRepository entrepriseRepository;
    /** Seuls les jetons sans entreprise emis avant cet instant sont toleres (transition). */
    private final Instant demarrage;

    @Autowired
    public JwtUtilisateurConverter(UtilisateurRepository utilisateurRepository,
                                   EntrepriseRepository entrepriseRepository) {
        this(utilisateurRepository, entrepriseRepository, Instant.now());
    }

    /** Pour les tests : instant de demarrage impose. */
    JwtUtilisateurConverter(UtilisateurRepository utilisateurRepository, EntrepriseRepository entrepriseRepository,
                            Instant demarrage) {
        this.utilisateurRepository = utilisateurRepository;
        this.entrepriseRepository = entrepriseRepository;
        this.demarrage = demarrage;
    }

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

    /**
     * Avec entreprise : chargement filtre sur cette entreprise, puis double verification de l'appartenance.
     * Sans entreprise : tolere seulement pour un jeton emis avant le demarrage (transition), en mode racine.
     */
    private Optional<Utilisateur> charger(Jwt jwt, UUID utilisateurId) {
        if (jwt.hasClaim(JwtService.CLAIM_ENTREPRISE)) {
            UUID entrepriseDuJeton = lireEntreprise(jwt);
            Optional<Utilisateur> utilisateur = ContexteEntreprise.executerPour(entrepriseDuJeton,
                    () -> utilisateurRepository.findById(utilisateurId));
            if (utilisateur.isPresent() && !entrepriseDuJeton.equals(utilisateur.get().getEntrepriseId())) {
                throw new InvalidBearerTokenException("Entreprise du jeton incohérente");
            }
            return utilisateur;
        }
        Instant emisLe = jwt.getIssuedAt();
        if (emisLe == null || !emisLe.isBefore(demarrage)) {
            throw new InvalidBearerTokenException("Entreprise absente du jeton");
        }
        return ContexteEntreprise.enModeRacine(() -> utilisateurRepository.findById(utilisateurId));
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
