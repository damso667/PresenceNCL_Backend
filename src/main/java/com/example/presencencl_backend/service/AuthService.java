package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.auth.AuthResponse;
import com.example.presencencl_backend.dto.auth.ChangementMotDePasseRequest;
import com.example.presencencl_backend.dto.auth.ConnexionRequest;
import com.example.presencencl_backend.dto.auth.RafraichirRequest;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.entity.RefreshToken;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Connexion, rafraichissement, deconnexion et changement de mot de passe.
 * <p>
 * Les methodes qui comptent les echecs utilisent {@code noRollbackFor = ApiException.class} :
 * le compteur de tentatives et le journal d'audit doivent etre enregistres meme quand la requete est refusee.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UtilisateurRepository utilisateurRepository;
    private final EntrepriseRepository entrepriseRepository;
    private final MotDePasseService motDePasseService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final SecuriteProperties props;

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse connecter(ConnexionRequest requete) {
        Instant maintenant = Instant.now();
        Utilisateur utilisateur = rechercher(requete.identifiant()).orElse(null);

        if (utilisateur == null) {
            motDePasseService.simulerVerification(requete.motDePasse());
            auditService.enregistrer(ActionAudit.CONNEXION_ECHOUEE, null, null, "Identifiant inconnu");
            throw new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        if (utilisateur.estVerrouille(maintenant)) {
            // meme reponse qu'un mauvais mot de passe : on ne confirme pas l'existence du compte
            motDePasseService.simulerVerification(requete.motDePasse());
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.CONNEXION_ECHOUEE, null,
                    utilisateur.getId(), "Compte verrouillé");
            throw new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        if (!motDePasseService.correspond(requete.motDePasse(), utilisateur.getMotDePasse())) {
            enregistrerEchec(utilisateur, maintenant);
            throw new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }

        utilisateur.reinitialiserTentatives();
        if (!utilisateur.isActif()) {
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.CONNEXION_ECHOUEE, null,
                    utilisateur.getId(), "Compte désactivé");
            throw new ApiException(CodeErreur.COMPTE_DESACTIVE);
        }
        // seulement apres des identifiants valides : le statut de l'entreprise n'est jamais revele sans eux
        if (!entrepriseActive(utilisateur)) {
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.CONNEXION_ECHOUEE, null,
                    utilisateur.getId(), "Entreprise suspendue");
            throw new ApiException(CodeErreur.ENTREPRISE_SUSPENDUE);
        }

        String appareilId = normaliser(requete.appareilId());
        verifierAppareil(utilisateur, appareilId, maintenant);

        utilisateur.setDerniereConnexion(maintenant);
        auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.CONNEXION_REUSSIE,
                utilisateur.getId(), utilisateur.getId(), appareilId == null ? "web" : "mobile");
        return ouvrirSession(utilisateur, appareilId, UUID.randomUUID());
    }

    /**
     * Rotation : le refresh token presente est consomme et remplace par un nouveau.
     * Si un jeton deja consomme est presente une seconde fois, c'est le signe d'un vol :
     * toute la famille (la session complete) est revoquee.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse rafraichir(RafraichirRequest requete) {
        Instant maintenant = Instant.now();
        RefreshToken jeton = refreshTokenService.trouverPourMiseAJour(requete.refreshToken())
                .orElseThrow(() -> new ApiException(CodeErreur.SESSION_INVALIDE));
        Utilisateur utilisateur = jeton.getUtilisateur();

        if (jeton.getUtiliseLe() != null || jeton.getRevoqueLe() != null) {
            refreshTokenService.revoquerFamille(jeton.getFamille());
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.REUTILISATION_REFRESH_TOKEN,
                    null, utilisateur.getId(), "Refresh token rejoué : session révoquée");
            throw new ApiException(CodeErreur.SESSION_INVALIDE);
        }
        if (!jeton.getExpireLe().isAfter(maintenant)) {
            throw new ApiException(CodeErreur.SESSION_EXPIREE);
        }

        String appareilId = normaliser(requete.appareilId());
        boolean appareilCoherent = Objects.equals(jeton.getAppareilId(), appareilId)
                && (appareilId == null || appareilId.equals(utilisateur.getAppareilId()));
        if (!utilisateur.isActif() || !appareilCoherent) {
            refreshTokenService.revoquerFamille(jeton.getFamille());
            throw new ApiException(CodeErreur.SESSION_INVALIDE);
        }
        // suspension temporaire : le jeton n'est ni consomme ni revoque, la session reprend a la reactivation
        if (!entrepriseActive(utilisateur)) {
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.CONNEXION_ECHOUEE, null,
                    utilisateur.getId(), "Rafraîchissement refusé : entreprise suspendue");
            throw new ApiException(CodeErreur.ENTREPRISE_SUSPENDUE);
        }

        jeton.setUtiliseLe(maintenant);
        return ouvrirSession(utilisateur, appareilId, jeton.getFamille());
    }

    @Transactional
    public void deconnecter(String refreshToken) {
        refreshTokenService.trouverPourMiseAJour(refreshToken).ifPresent(jeton -> {
            refreshTokenService.revoquerFamille(jeton.getFamille());
            Utilisateur utilisateur = jeton.getUtilisateur();
            UUID utilisateurId = utilisateur.getId();
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.DECONNEXION,
                    utilisateurId, utilisateurId, null);
        });
    }

    /**
     * Change le mot de passe, ferme toutes les autres sessions et renvoie une nouvelle paire de jetons.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse changerMotDePasse(UUID utilisateurId, String appareilId, ChangementMotDePasseRequest requete) {
        Instant maintenant = Instant.now();
        Utilisateur utilisateur = trouver(utilisateurId);

        if (!motDePasseService.correspond(requete.ancienMotDePasse(), utilisateur.getMotDePasse())) {
            enregistrerEchec(utilisateur, maintenant);
            throw new ApiException(CodeErreur.MOT_DE_PASSE_ACTUEL_INCORRECT);
        }
        if (requete.nouveauMotDePasse().equals(requete.ancienMotDePasse())) {
            throw new ApiException(CodeErreur.MOT_DE_PASSE_IDENTIQUE);
        }
        motDePasseService.verifierRobustesse(requete.nouveauMotDePasse(), utilisateur);

        utilisateur.setMotDePasse(motDePasseService.hacher(requete.nouveauMotDePasse()));
        utilisateur.setDoitChangerMdp(false);
        utilisateur.reinitialiserTentatives();
        utilisateur.invaliderSessions();
        refreshTokenService.revoquerTout(utilisateur.getId());
        auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.MOT_DE_PASSE_MODIFIE,
                utilisateur.getId(), utilisateur.getId(), null);

        return ouvrirSession(utilisateur, normaliser(appareilId), UUID.randomUUID());
    }

    @Transactional(readOnly = true)
    public UtilisateurResponse moi(UUID utilisateurId) {
        return UtilisateurResponse.depuis(trouver(utilisateurId));
    }

    // ------------------------------------------------------------------ interne

    /**
     * Appele en mode racine (toutes entreprises). Si l'identifiant existe dans plusieurs entreprises, on ne peut pas
     * savoir quel compte est vise : la connexion est refusee comme un identifiant inconnu
     * (le code entreprise a la connexion arrive au module 2).
     */
    private Optional<Utilisateur> rechercher(String identifiant) {
        String valeur = identifiant.trim();
        List<Utilisateur> trouves = valeur.contains("@")
                ? utilisateurRepository.findAllByEmailIgnoreCase(valeur)
                : utilisateurRepository.findAllByMatriculeIgnoreCase(valeur);
        if (trouves.size() > 1) {
            log.warn("Connexion refusée : identifiant présent dans {} entreprises (code entreprise requis)",
                    trouves.size());
            return Optional.empty();
        }
        return trouves.stream().findFirst();
    }

    /** Entreprise absente (impossible, cle etrangere) ou SUSPENDUE : refus, par prudence. */
    private boolean entrepriseActive(Utilisateur utilisateur) {
        return entrepriseRepository.findById(utilisateur.getEntrepriseId())
                .map(e -> e.getStatut() == StatutEntreprise.ACTIVE)
                .orElse(false);
    }

    private Utilisateur trouver(UUID utilisateurId) {
        return utilisateurRepository.findById(utilisateurId)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
    }

    private void enregistrerEchec(Utilisateur utilisateur, Instant maintenant) {
        utilisateur.setTentativesEchouees(utilisateur.getTentativesEchouees() + 1);
        if (utilisateur.getTentativesEchouees() >= props.maxTentativesEchouees()) {
            utilisateur.setTentativesEchouees(0);
            utilisateur.setVerrouilleJusquA(maintenant.plus(props.dureeVerrouillage()));
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.COMPTE_VERROUILLE,
                    null, utilisateur.getId(),
                    "Verrouillé jusqu'à " + utilisateur.getVerrouilleJusquA());
        } else {
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.CONNEXION_ECHOUEE,
                    null, utilisateur.getId(),
                    "Mot de passe incorrect (" + utilisateur.getTentativesEchouees() + ")");
        }
    }

    /**
     * Un employe doit se connecter depuis son telephone. Le premier telephone utilise est lie au compte ;
     * ensuite, tout autre telephone est refuse jusqu'a ce que l'administrateur reinitialise l'appareil.
     */
    private void verifierAppareil(Utilisateur utilisateur, String appareilId, Instant maintenant) {
        if (appareilId == null) {
            if (utilisateur.getRole() == Role.EMPLOYE) {
                throw new ApiException(CodeErreur.APPAREIL_REQUIS);
            }
            return;
        }
        if (utilisateur.getAppareilId() == null) {
            if (utilisateurRepository.existsByAppareilIdAndIdNot(appareilId, utilisateur.getId())) {
                auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.APPAREIL_REFUSE,
                        null, utilisateur.getId(),
                        "Appareil déjà associé à un autre compte");
                throw new ApiException(CodeErreur.APPAREIL_DEJA_ASSOCIE);
            }
            utilisateur.setAppareilId(appareilId);
            utilisateur.setAppareilLieLe(maintenant);
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.APPAREIL_LIE,
                    utilisateur.getId(), utilisateur.getId(), null);
        } else if (!utilisateur.getAppareilId().equals(appareilId)) {
            auditService.enregistrerPour(utilisateur.getEntrepriseId(), ActionAudit.APPAREIL_REFUSE, null,
                    utilisateur.getId(), "Appareil non reconnu");
            throw new ApiException(CodeErreur.APPAREIL_NON_RECONNU);
        }
    }

    private AuthResponse ouvrirSession(Utilisateur utilisateur, String appareilId, UUID famille) {
        Duration dureeRefresh = appareilId != null ? props.dureeRefreshTokenMobile() : props.dureeRefreshTokenWeb();
        RefreshTokenService.JetonGenere refresh =
                refreshTokenService.creer(utilisateur, appareilId, famille, dureeRefresh);
        String accessToken = jwtService.generer(utilisateur, appareilId);
        return new AuthResponse(
                accessToken,
                "Bearer",
                props.dureeAccessToken().toSeconds(),
                refresh.valeur(),
                refresh.expireLe(),
                utilisateur.isDoitChangerMdp(),
                UtilisateurResponse.depuis(utilisateur)
        );
    }

    private static String normaliser(String appareilId) {
        return appareilId == null || appareilId.isBlank() ? null : appareilId.trim();
    }
}
