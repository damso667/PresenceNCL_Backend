package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.auth.UtilisateurResponse;
import com.example.presencencl_backend.dto.employe.JournalAuditResponse;
import com.example.presencencl_backend.dto.employe.ModificationProfilRequest;
import com.example.presencencl_backend.dto.employe.ModificationUtilisateurRequest;
import com.example.presencencl_backend.dto.employe.UtilisateurDetailResponse;
import com.example.presencencl_backend.entity.JournalAudit;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.repository.UtilisateurSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gestion des employes : recherche, fiche, modification, role, desactivation, historique et profil personnel.
 * <p>
 * Regles :
 * <ul>
 *     <li>un compte n'est jamais supprime, il est desactive (l'historique des presences doit rester) ;</li>
 *     <li>un admin ne peut ni se desactiver ni changer son propre role ;</li>
 *     <li>il reste toujours au moins un administrateur actif ;</li>
 *     <li>chaque modification est tracee dans le journal d'audit avec l'ancienne et la nouvelle valeur.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EmployeService {

    public static final int TAILLE_PAGE_MAX = 100;
    public static final Set<String> TRIS_AUTORISES = Set.of(
            "nom", "prenom", "email", "matricule", "poste", "departement",
            "dateEmbauche", "derniereConnexion", "creeLe");

    private final UtilisateurRepository utilisateurRepository;
    private final JournalAuditRepository journalAuditRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    // ------------------------------------------------------------------ admin : consultation

    @Transactional(readOnly = true)
    public PageResponse<UtilisateurResponse> rechercher(String texte, Role role, Boolean actif, String departement,
                                                        int page, int taille, String tri, String ordre) {
        verifierPagination(page, taille);
        Pageable pageable = PageRequest.of(page, taille, construireTri(tri, ordre));
        Page<Utilisateur> resultat = utilisateurRepository.findAll(
                UtilisateurSpecifications.rechercher(texte, role, actif, departement), pageable);
        return PageResponse.depuis(resultat, UtilisateurResponse::depuis);
    }

    @Transactional(readOnly = true)
    public UtilisateurDetailResponse detail(UUID utilisateurId) {
        return UtilisateurDetailResponse.depuis(trouver(utilisateurId));
    }

    @Transactional(readOnly = true)
    public PageResponse<JournalAuditResponse> historique(UUID utilisateurId, int page, int taille) {
        trouver(utilisateurId);
        verifierPagination(page, taille);
        Page<JournalAudit> entrees = journalAuditRepository.findByEntrepriseIdAndCibleId(
                ContexteEntreprise.exiger(), utilisateurId,
                PageRequest.of(page, taille, Sort.by(Sort.Direction.DESC, "horodatage", "id")));

        // noms des acteurs charges en une seule requete
        Set<UUID> acteurIds = entrees.stream().map(JournalAudit::getActeurId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> noms = utilisateurRepository.findAllById(acteurIds).stream()
                .collect(Collectors.toMap(Utilisateur::getId, u -> u.getPrenom() + " " + u.getNom()));

        Function<JournalAudit, JournalAuditResponse> conversion = e -> new JournalAuditResponse(
                e.getId(), e.getHorodatage(), e.getAction(), e.getActeurId(),
                e.getActeurId() == null ? "Système" : noms.getOrDefault(e.getActeurId(), "Utilisateur supprimé"),
                e.getAdresseIp(), e.getDetails());
        return PageResponse.depuis(entrees, conversion);
    }

    // ------------------------------------------------------------------ admin : modifications

    @Transactional
    public UtilisateurDetailResponse modifier(UUID adminId, UUID utilisateurId, ModificationUtilisateurRequest requete) {
        Utilisateur u = trouver(utilisateurId);
        String email = Normalisation.email(requete.email());
        String matricule = Normalisation.matricule(requete.matricule());
        if (utilisateurRepository.existsByEmailIgnoreCaseAndIdNot(email, utilisateurId)) {
            throw new ApiException(CodeErreur.EMAIL_DEJA_UTILISE);
        }
        if (matricule != null && utilisateurRepository.existsByMatriculeIgnoreCaseAndIdNot(matricule, utilisateurId)) {
            throw new ApiException(CodeErreur.MATRICULE_DEJA_UTILISE);
        }

        List<String> changements = new ArrayList<>();
        appliquer(changements, "nom", u.getNom(), requete.nom().trim(), u::setNom);
        appliquer(changements, "prenom", u.getPrenom(), requete.prenom().trim(), u::setPrenom);
        appliquer(changements, "email", u.getEmail(), email, u::setEmail);
        appliquer(changements, "matricule", u.getMatricule(), matricule, u::setMatricule);
        appliquer(changements, "telephone", u.getTelephone(), Normalisation.telephone(requete.telephone()), u::setTelephone);
        appliquer(changements, "poste", u.getPoste(), Normalisation.texte(requete.poste()), u::setPoste);
        appliquer(changements, "departement", u.getDepartement(), Normalisation.texte(requete.departement()), u::setDepartement);
        appliquer(changements, "dateEmbauche", u.getDateEmbauche(), requete.dateEmbauche(), u::setDateEmbauche);

        if (!changements.isEmpty()) {
            auditService.enregistrer(ActionAudit.UTILISATEUR_MODIFIE, adminId, u.getId(), String.join(" ; ", changements));
        }
        return UtilisateurDetailResponse.depuis(u);
    }

    /**
     * Change le role et ferme les sessions du compte : il devra se reconnecter avec ses nouveaux droits.
     */
    @Transactional
    public UtilisateurDetailResponse changerRole(UUID adminId, UUID utilisateurId, Role nouveauRole) {
        if (nouveauRole == Role.BORNE) {
            throw new ApiException(CodeErreur.ROLE_BORNE_RESERVE);
        }
        interdireSurSoi(adminId, utilisateurId);
        Utilisateur u = trouver(utilisateurId);
        if (u.getRole() == nouveauRole) {
            return UtilisateurDetailResponse.depuis(u);
        }
        if (u.getRole() == Role.ADMIN) {
            verifierPasDernierAdmin(u);
        }
        Role ancienRole = u.getRole();
        u.setRole(nouveauRole);
        fermerSessions(u);
        auditService.enregistrer(ActionAudit.ROLE_MODIFIE, adminId, u.getId(), ancienRole + " → " + nouveauRole);
        return UtilisateurDetailResponse.depuis(u);
    }

    /**
     * Desactivation immediate : sessions revoquees, telephone dissocie. L'historique est conserve.
     */
    @Transactional
    public UtilisateurDetailResponse desactiver(UUID adminId, UUID utilisateurId, String motif) {
        interdireSurSoi(adminId, utilisateurId);
        Utilisateur u = trouver(utilisateurId);
        if (!u.isActif()) {
            throw new ApiException(CodeErreur.COMPTE_DEJA_DESACTIVE);
        }
        if (u.getRole() == Role.ADMIN) {
            verifierPasDernierAdmin(u);
        }
        u.setActif(false);
        u.setDesactiveLe(Instant.now());
        u.setMotifDesactivation(Normalisation.texte(motif));
        u.delierAppareil();
        fermerSessions(u);
        auditService.enregistrer(ActionAudit.COMPTE_DESACTIVE, adminId, u.getId(), u.getMotifDesactivation());
        return UtilisateurDetailResponse.depuis(u);
    }

    @Transactional
    public UtilisateurDetailResponse reactiver(UUID adminId, UUID utilisateurId) {
        Utilisateur u = trouver(utilisateurId);
        if (u.isActif()) {
            throw new ApiException(CodeErreur.COMPTE_DEJA_ACTIF);
        }
        u.setActif(true);
        u.setDesactiveLe(null);
        u.setMotifDesactivation(null);
        u.reinitialiserTentatives();
        auditService.enregistrer(ActionAudit.COMPTE_REACTIVE, adminId, u.getId(), null);
        return UtilisateurDetailResponse.depuis(u);
    }

    // ------------------------------------------------------------------ employe : son propre profil

    @Transactional
    public UtilisateurResponse modifierProfil(UUID utilisateurId, ModificationProfilRequest requete) {
        Utilisateur u = trouver(utilisateurId);
        List<String> changements = new ArrayList<>();
        appliquer(changements, "telephone", u.getTelephone(), Normalisation.telephone(requete.telephone()), u::setTelephone);
        if (!changements.isEmpty()) {
            auditService.enregistrer(ActionAudit.PROFIL_MODIFIE, u.getId(), u.getId(), String.join(" ; ", changements));
        }
        return UtilisateurResponse.depuis(u);
    }

    @Transactional(readOnly = true)
    public UtilisateurResponse profil(UUID utilisateurId) {
        return UtilisateurResponse.depuis(trouver(utilisateurId));
    }

    // ------------------------------------------------------------------ interne

    private Utilisateur trouver(UUID utilisateurId) {
        return utilisateurRepository.findById(utilisateurId)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
    }

    private static void interdireSurSoi(UUID adminId, UUID utilisateurId) {
        if (adminId.equals(utilisateurId)) {
            throw new ApiException(CodeErreur.ACTION_SUR_SOI_INTERDITE);
        }
    }

    /** Verrouille les admins actifs puis compte : protege aussi contre deux operations simultanees. */
    private void verifierPasDernierAdmin(Utilisateur admin) {
        if (!admin.isActif()) {
            return;
        }
        List<Utilisateur> adminsActifs = utilisateurRepository.verrouillerActifsParRole(Role.ADMIN);
        if (adminsActifs.size() <= 1) {
            throw new ApiException(CodeErreur.DERNIER_ADMIN);
        }
    }

    private void fermerSessions(Utilisateur u) {
        u.invaliderSessions();
        refreshTokenService.revoquerTout(u.getId());
    }

    private static <T> void appliquer(List<String> changements, String champ, T avant, T apres,
                                      Consumer<T> modification) {
        if (!Objects.equals(avant, apres)) {
            changements.add(champ + " : " + afficher(avant) + " → " + afficher(apres));
            modification.accept(apres);
        }
    }

    private static String afficher(Object valeur) {
        return valeur == null ? "(vide)" : valeur.toString();
    }

    private static Sort construireTri(String tri, String ordre) {
        if (!TRIS_AUTORISES.contains(tri)) {
            throw new ApiException(CodeErreur.REQUETE_INVALIDE,
                    "Tri impossible sur '" + tri + "'. Valeurs possibles : " + String.join(", ", TRIS_AUTORISES));
        }
        Sort.Direction direction = switch (ordre.toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new ApiException(CodeErreur.REQUETE_INVALIDE, "L'ordre doit être 'asc' ou 'desc'");
        };
        // prenom puis id en second critere : l'ordre reste stable d'une page a l'autre
        return Sort.by(direction, tri).and(Sort.by("prenom")).and(Sort.by("id"));
    }

    private static void verifierPagination(int page, int taille) {
        if (page < 0) {
            throw new ApiException(CodeErreur.REQUETE_INVALIDE, "Le numéro de page doit être supérieur ou égal à 0");
        }
        if (taille < 1 || taille > TAILLE_PAGE_MAX) {
            throw new ApiException(CodeErreur.REQUETE_INVALIDE,
                    "La taille de page doit être comprise entre 1 et " + TAILLE_PAGE_MAX);
        }
    }
}
