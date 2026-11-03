package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.InitialisationProprietaire;
import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.plateforme.ComptePlateformeResponse;
import com.example.presencencl_backend.dto.plateforme.PlateformeAuthResponse;
import com.example.presencencl_backend.dto.plateforme.PlateformeChangementMotDePasseRequest;
import com.example.presencencl_backend.dto.plateforme.PlateformeConnexionRequest;
import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.ComptePlateformeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Authentification du proprietaire de la plateforme (console /api/plateforme).
 * <p>
 * Meme logique que AuthService : reponse identique pour un email inconnu, un compte verrouille ou un mauvais mot de
 * passe ; verrouillage temporaire apres {@code max-tentatives-echouees} echecs. Les methodes qui comptent les echecs
 * utilisent {@code noRollbackFor = ApiException.class} pour conserver le compteur et le journal.
 * Le contexte d'entreprise reste ferme : la table compte_plateforme n'est pas filtree et le journal est sans entreprise.
 */
@Service
@RequiredArgsConstructor
public class PlateformeAuthService {

    private final ComptePlateformeRepository comptePlateformeRepository;
    private final MotDePasseService motDePasseService;
    private final JwtPlateformeService jwtPlateformeService;
    private final AuditService auditService;
    private final SecuriteProperties props;

    @Transactional(noRollbackFor = ApiException.class)
    public PlateformeAuthResponse connecter(PlateformeConnexionRequest requete) {
        Instant maintenant = Instant.now();
        ComptePlateforme compte = comptePlateformeRepository.findByEmailIgnoreCase(requete.emailNormalise()).orElse(null);
        if (compte == null) {
            motDePasseService.simulerVerification(requete.motDePasse());
            auditService.enregistrer(ActionAudit.PLATEFORME_CONNEXION_ECHOUEE, null, null, "Identifiant inconnu");
            throw new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        if (compte.estVerrouille(maintenant)) {
            motDePasseService.simulerVerification(requete.motDePasse());
            auditService.enregistrer(ActionAudit.PLATEFORME_CONNEXION_ECHOUEE, null, compte.getId(), "Compte verrouillé");
            throw new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        if (!motDePasseService.correspond(requete.motDePasse(), compte.getMotDePasse())) {
            enregistrerEchec(compte, maintenant);
            throw new ApiException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }

        compte.reinitialiserTentatives();
        if (!compte.isActif()) {
            auditService.enregistrer(ActionAudit.PLATEFORME_CONNEXION_ECHOUEE, null, compte.getId(), "Compte désactivé");
            throw new ApiException(CodeErreur.COMPTE_DESACTIVE);
        }
        compte.setDerniereConnexion(maintenant);
        auditService.enregistrer(ActionAudit.PLATEFORME_CONNEXION_REUSSIE, compte.getId(), compte.getId(), null);
        return session(compte);
    }

    @Transactional(readOnly = true)
    public ComptePlateformeResponse moi(UUID compteId) {
        return ComptePlateformeResponse.depuis(trouver(compteId));
    }

    /** Invalide immediatement tous les jetons emis pour ce compte. */
    @Transactional
    public void deconnecter(UUID compteId) {
        ComptePlateforme compte = trouver(compteId);
        compte.invaliderSessions();
        auditService.enregistrer(ActionAudit.PLATEFORME_DECONNEXION, compte.getId(), compte.getId(), null);
    }

    /** Change le mot de passe, ferme toutes les sessions et renvoie un nouveau jeton. */
    @Transactional(noRollbackFor = ApiException.class)
    public PlateformeAuthResponse changerMotDePasse(UUID compteId, PlateformeChangementMotDePasseRequest requete) {
        Instant maintenant = Instant.now();
        ComptePlateforme compte = trouver(compteId);
        if (!motDePasseService.correspond(requete.actuel(), compte.getMotDePasse())) {
            enregistrerEchec(compte, maintenant);
            throw new ApiException(CodeErreur.MOT_DE_PASSE_ACTUEL_INCORRECT);
        }
        if (requete.nouveau().equals(requete.actuel())) {
            throw new ApiException(CodeErreur.MOT_DE_PASSE_IDENTIQUE);
        }
        verifierRobustesse(requete.nouveau());

        compte.setMotDePasse(motDePasseService.hacher(requete.nouveau()));
        compte.reinitialiserTentatives();
        compte.invaliderSessions();
        auditService.enregistrer(ActionAudit.PLATEFORME_MDP_CHANGE, compte.getId(), compte.getId(), null);
        return session(compte);
    }

    // ------------------------------------------------------------------ interne

    /** 16 caracteres minimum (phrase de passe), 72 octets maximum (limite de BCrypt). */
    static void verifierRobustesse(String motDePasse) {
        int minimum = InitialisationProprietaire.LONGUEUR_MIN_MOT_DE_PASSE;
        if (motDePasse.length() < minimum
                || motDePasse.getBytes(StandardCharsets.UTF_8).length > MotDePasseService.OCTETS_MAX) {
            throw new ApiException(CodeErreur.MOT_DE_PASSE_TROP_FAIBLE, "Le mot de passe doit contenir au moins "
                    + minimum + " caractères et au plus " + MotDePasseService.OCTETS_MAX + " octets");
        }
    }

    private ComptePlateforme trouver(UUID compteId) {
        return comptePlateformeRepository.findById(compteId)
                .orElseThrow(() -> new ApiException(CodeErreur.SESSION_INVALIDE));
    }

    private void enregistrerEchec(ComptePlateforme compte, Instant maintenant) {
        compte.setTentativesEchouees(compte.getTentativesEchouees() + 1);
        if (compte.getTentativesEchouees() >= props.maxTentativesEchouees()) {
            compte.setTentativesEchouees(0);
            compte.setVerrouilleJusquA(maintenant.plus(props.dureeVerrouillage()));
            auditService.enregistrer(ActionAudit.PLATEFORME_COMPTE_VERROUILLE, null, compte.getId(),
                    "Verrouillé jusqu'à " + compte.getVerrouilleJusquA());
        } else {
            auditService.enregistrer(ActionAudit.PLATEFORME_CONNEXION_ECHOUEE, null, compte.getId(),
                    "Mot de passe incorrect (" + compte.getTentativesEchouees() + ")");
        }
    }

    private PlateformeAuthResponse session(ComptePlateforme compte) {
        return new PlateformeAuthResponse(jwtPlateformeService.generer(compte),
                JwtPlateformeService.DUREE_JETON.toSeconds(), ComptePlateformeResponse.depuis(compte));
    }
}
