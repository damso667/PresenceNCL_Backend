package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.auth.CompteCreeResponse;
import com.example.presencencl_backend.dto.auth.CreationCompteRequest;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Actions de l'administrateur liees aux comptes : creation, mot de passe, deverrouillage, appareil.
 */
@Service
@RequiredArgsConstructor
public class AdminCompteService {

    private final UtilisateurRepository utilisateurRepository;
    private final MotDePasseService motDePasseService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    @Transactional
    public CompteCreeResponse creerCompte(UUID adminId, CreationCompteRequest requete) {
        if (requete.role() == com.example.presencencl_backend.enumerate.Role.BORNE) {
            throw new ApiException(CodeErreur.ROLE_BORNE_RESERVE);
        }
        String email = Normalisation.email(requete.email());
        String matricule = Normalisation.matricule(requete.matricule());
        if (utilisateurRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(CodeErreur.EMAIL_DEJA_UTILISE);
        }
        if (matricule != null && utilisateurRepository.existsByMatriculeIgnoreCase(matricule)) {
            throw new ApiException(CodeErreur.MATRICULE_DEJA_UTILISE);
        }

        String motDePasseTemporaire = motDePasseService.genererTemporaire();
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setMatricule(matricule);
        utilisateur.setNom(requete.nom().trim());
        utilisateur.setPrenom(requete.prenom().trim());
        utilisateur.setEmail(email);
        utilisateur.setRole(requete.role());
        utilisateur.setTelephone(Normalisation.telephone(requete.telephone()));
        utilisateur.setPoste(Normalisation.texte(requete.poste()));
        utilisateur.setDepartement(Normalisation.texte(requete.departement()));
        utilisateur.setDateEmbauche(requete.dateEmbauche());
        utilisateur.setMotDePasse(motDePasseService.hacher(motDePasseTemporaire));
        utilisateur.setDoitChangerMdp(true);
        utilisateurRepository.save(utilisateur);

        auditService.enregistrer(ActionAudit.COMPTE_CREE, adminId, utilisateur.getId(), "Rôle " + requete.role());
        return new CompteCreeResponse(UtilisateurResponse.depuis(utilisateur), motDePasseTemporaire);
    }

    /** Nouveau mot de passe temporaire : deverrouille le compte et ferme toutes ses sessions. */
    @Transactional
    public CompteCreeResponse reinitialiserMotDePasse(UUID adminId, UUID utilisateurId) {
        Utilisateur utilisateur = trouver(utilisateurId);
        String motDePasseTemporaire = motDePasseService.genererTemporaire();
        utilisateur.setMotDePasse(motDePasseService.hacher(motDePasseTemporaire));
        utilisateur.setDoitChangerMdp(true);
        utilisateur.reinitialiserTentatives();
        fermerSessions(utilisateur);
        auditService.enregistrer(ActionAudit.MOT_DE_PASSE_REINITIALISE, adminId, utilisateur.getId(), null);
        return new CompteCreeResponse(UtilisateurResponse.depuis(utilisateur), motDePasseTemporaire);
    }

    @Transactional
    public UtilisateurResponse deverrouiller(UUID adminId, UUID utilisateurId) {
        Utilisateur utilisateur = trouver(utilisateurId);
        utilisateur.reinitialiserTentatives();
        auditService.enregistrer(ActionAudit.COMPTE_DEVERROUILLE, adminId, utilisateur.getId(), null);
        return UtilisateurResponse.depuis(utilisateur);
    }

    /** A utiliser quand l'employe change ou perd son telephone : le prochain telephone utilise sera lie. */
    @Transactional
    public UtilisateurResponse reinitialiserAppareil(UUID adminId, UUID utilisateurId) {
        Utilisateur utilisateur = trouver(utilisateurId);
        utilisateur.delierAppareil();
        fermerSessions(utilisateur);
        auditService.enregistrer(ActionAudit.APPAREIL_REINITIALISE, adminId, utilisateur.getId(), null);
        return UtilisateurResponse.depuis(utilisateur);
    }

    private Utilisateur trouver(UUID utilisateurId) {
        return utilisateurRepository.findById(utilisateurId)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
    }

    private void fermerSessions(Utilisateur utilisateur) {
        utilisateur.invaliderSessions();
        refreshTokenService.revoquerTout(utilisateur.getId());
    }
}
