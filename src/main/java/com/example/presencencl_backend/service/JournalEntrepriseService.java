package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.journal.JournalEntrepriseResponse;
import com.example.presencencl_backend.entity.JournalAudit;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CategorieJournal;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Journal de l'entreprise courante pour l'admin (GET /api/admin/journal) : connexions, comptes, pointages, congés,
 * calendrier et entreprise, du plus récent au plus ancien.
 * <p>
 * Le filtre d'entreprise est explicite (JournalAudit n'est pas filtré par Hibernate) : les lignes d'une autre
 * entreprise et les lignes sans entreprise n'apparaissent jamais. Les actions {@code PLATEFORME_*} sont exclues.
 * La consultation elle-même n'est pas journalisée (trop de bruit).
 */
@Service
@RequiredArgsConstructor
public class JournalEntrepriseService {

    public static final int TAILLE_PAGE_MAX = 100;
    static final String SYSTEME = "Système";
    static final String BORNE = "Borne";
    static final String COMPTE_INCONNU = "Compte inconnu";

    /** Bornes utilisées quand du / au sont absents (aucune ligne n'est hors de cet intervalle). */
    static final Instant DEBUT_ABSENT = Instant.EPOCH;
    static final Instant FIN_ABSENTE = Instant.parse("9999-12-31T00:00:00Z");

    private final JournalAuditRepository journalAuditRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final ParametresService parametresService;

    /**
     * @param categorie facultative : null = toutes les catégories
     * @param du        facultatif, inclus, dans le fuseau de l'entreprise
     * @param au        facultatif, inclus, dans le fuseau de l'entreprise
     */
    @Transactional(readOnly = true)
    public PageResponse<JournalEntrepriseResponse> consulter(int page, int taille, CategorieJournal categorie,
                                                             LocalDate du, LocalDate au) {
        verifierPagination(page, taille);
        if (du != null && au != null && du.isAfter(au)) {
            throw new ApiException(CodeErreur.PERIODE_INVALIDE,
                    "La date de début doit précéder ou égaler la date de fin");
        }
        UUID entrepriseId = ContexteEntreprise.exiger();
        Set<ActionAudit> actions = categorie == null ? CategorieJournal.actionsVisibles() : categorie.actions();

        Instant debut = DEBUT_ABSENT;
        Instant fin = FIN_ABSENTE;
        if (du != null || au != null) {
            ZoneId fuseau = parametresService.fuseau();
            if (du != null) {
                debut = du.atStartOfDay(fuseau).toInstant();
            }
            if (au != null) {
                fin = au.plusDays(1).atStartOfDay(fuseau).toInstant();
            }
        }

        Page<JournalAudit> entrees = journalAuditRepository
                .findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                        entrepriseId, actions,
                        debut, fin, PageRequest.of(page, taille, Sort.by(Sort.Direction.DESC, "horodatage", "id")));

        // acteurs et cibles de la page resolus en une seule requete (filtree par l'entreprise courante, @TenantId)
        Set<UUID> ids = entrees.stream()
                .flatMap(e -> Stream.of(e.getActeurId(), e.getCibleId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        Map<UUID, String> noms = ids.isEmpty() ? Map.of() : utilisateurRepository.findAllById(ids).stream()
                .filter(u -> entrepriseId.equals(u.getEntrepriseId()))
                .collect(Collectors.toMap(Utilisateur::getId, JournalEntrepriseService::nomAffiche));

        return PageResponse.depuis(entrees, e -> new JournalEntrepriseResponse(
                e.getId(),
                e.getHorodatage(),
                e.getAction(),
                CategorieJournal.de(e.getAction()).orElse(null),
                e.getActeurId() == null ? SYSTEME : noms.getOrDefault(e.getActeurId(), COMPTE_INCONNU),
                // la cible n'est pas toujours un compte (jour ferie, periode d'absence...) : null si non resolue
                e.getCibleId() == null ? null : noms.get(e.getCibleId()),
                e.getAdresseIp(),
                e.getDetails()));
    }

    private static String nomAffiche(Utilisateur u) {
        return u.getRole() == Role.BORNE ? BORNE : u.getPrenom() + " " + u.getNom();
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
