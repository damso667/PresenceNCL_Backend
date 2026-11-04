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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Journal de l'entreprise (vue admin), sans base ni Spring : filtre d'entreprise explicite (jamais une autre
 * entreprise, jamais les lignes sans entreprise), periode dans le fuseau de l'entreprise, noms resolus en une requete.
 */
class JournalEntrepriseServiceTest {

    private static final UUID ENTREPRISE_A = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID ENTREPRISE_B = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");
    private static final UUID ADMIN = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EMPLOYE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID BORNE = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID PERIODE = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID EMPLOYE_DE_B = UUID.fromString("55555555-5555-5555-5555-555555555555");

    private final JournalAuditRepository journal = mock(JournalAuditRepository.class);
    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final ParametresService parametres = mock(ParametresService.class);
    private final JournalEntrepriseService service = new JournalEntrepriseService(journal, utilisateurs, parametres);

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void leFiltreDEntrepriseEstCeluiDuContexteEtExclutLaPlateforme() {
        renvoyer(List.of());

        dansA(() -> service.consulter(0, 50, null, null, null));

        ArgumentCaptor<Collection<ActionAudit>> actions = ArgumentCaptor.captor();
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.captor();
        verify(journal).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_A), actions.capture(), eq(JournalEntrepriseService.DEBUT_ABSENT),
                eq(JournalEntrepriseService.FIN_ABSENTE), pageable.capture());
        assertThat(actions.getValue())
                .isEqualTo(CategorieJournal.actionsVisibles())
                .noneMatch(CategorieJournal::estActionPlateforme);
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
        assertThat(pageable.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Direction.DESC, "horodatage", "id"));
        verifyNoInteractions(parametres);
    }

    @Test
    void unAdminDeANInterrogeJamaisLEntrepriseBNiLesLignesSansEntreprise() {
        renvoyer(List.of());

        dansA(() -> service.consulter(0, 50, null, null, null));
        ContexteEntreprise.executerPour(ENTREPRISE_B, () -> service.consulter(0, 50, null, null, null));

        verify(journal, times(1)).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_A), anyCollection(), any(), any(), any());
        verify(journal, times(1)).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_B), anyCollection(), any(), any(), any());
        verify(journal, never()).findByEntrepriseIdIsNullAndActionIn(any(), any());
        verify(journal, never()).findAll(any(Pageable.class));
    }

    @Test
    void sansEntrepriseCouranteRienNEstLu() {
        renvoyer(List.of());

        assertThatThrownBy(() -> service.consulter(0, 50, null, null, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ContexteEntreprise.enModeRacine(() -> service.consulter(0, 50, null, null, null)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(journal, utilisateurs);
    }

    @Test
    void laCategorieRestreintLesActions() {
        renvoyer(List.of());

        dansA(() -> service.consulter(0, 50, CategorieJournal.CONGES, null, null));

        verify(journal).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_A), eq(CategorieJournal.CONGES.actions()), any(), any(), any());
    }

    @Test
    void duEtAuSontInclusDansLeFuseauDeLEntreprise() {
        renvoyer(List.of());
        when(parametres.fuseau()).thenReturn(ZoneId.of("Africa/Douala")); // UTC+1

        dansA(() -> service.consulter(0, 50, null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 3)));

        verify(journal).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_A), anyCollection(),
                eq(Instant.parse("2026-10-31T23:00:00Z")),  // 01/11 00:00 a Douala, inclus
                eq(Instant.parse("2026-11-03T23:00:00Z")),  // 04/11 00:00 a Douala, exclu : tout le 03/11 compte
                any());
    }

    @Test
    void unSeulJourEtUneBorneOuverte() {
        renvoyer(List.of());
        when(parametres.fuseau()).thenReturn(ZoneId.of("Africa/Douala"));
        LocalDate jour = LocalDate.of(2026, 11, 4);

        dansA(() -> service.consulter(0, 50, null, jour, jour));
        dansA(() -> service.consulter(0, 50, null, null, jour));

        verify(journal).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_A), anyCollection(), eq(Instant.parse("2026-11-03T23:00:00Z")),
                eq(Instant.parse("2026-11-04T23:00:00Z")), any());
        verify(journal).findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                eq(ENTREPRISE_A), anyCollection(), eq(JournalEntrepriseService.DEBUT_ABSENT),
                eq(Instant.parse("2026-11-04T23:00:00Z")), any());
    }

    @Test
    void duApresAuEstRefuse() {
        assertThatThrownBy(() -> dansA(() ->
                service.consulter(0, 50, null, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 4))))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.PERIODE_INVALIDE));
        verifyNoInteractions(journal);
    }

    @Test
    void laPaginationEstBornee() {
        for (int[] invalide : new int[][]{{-1, 50}, {0, 0}, {0, 101}}) {
            assertThatThrownBy(() -> dansA(() -> service.consulter(invalide[0], invalide[1], null, null, null)))
                    .isInstanceOf(ApiException.class)
                    .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.REQUETE_INVALIDE));
        }
        verifyNoInteractions(journal);
    }

    @Test
    void lesNomsSontResolusEnUneSeuleRequete() {
        renvoyer(List.of(
                ligne(1L, ActionAudit.CONNEXION_ECHOUEE, null, EMPLOYE),
                ligne(2L, ActionAudit.COMPTE_DESACTIVE, ADMIN, EMPLOYE),
                ligne(3L, ActionAudit.POINTAGE_ENREGISTRE, EMPLOYE, BORNE),
                ligne(4L, ActionAudit.ABSENCE_JUSTIFIEE_ENREGISTREE, ADMIN, PERIODE),
                ligne(5L, ActionAudit.PARAMETRES_MODIFIES, ADMIN, null)));
        when(utilisateurs.findAllById(any())).thenReturn(List.of(
                utilisateur(ADMIN, ENTREPRISE_A, Role.ADMIN, "Awa", "Admin"),
                utilisateur(EMPLOYE, ENTREPRISE_A, Role.EMPLOYE, "Eric", "Employe"),
                utilisateur(BORNE, ENTREPRISE_A, Role.BORNE, "Borne", "Accueil")));

        PageResponse<JournalEntrepriseResponse> page = dansA(() -> service.consulter(0, 50, null, null, null));

        ArgumentCaptor<Iterable<UUID>> ids = ArgumentCaptor.captor();
        verify(utilisateurs, times(1)).findAllById(ids.capture());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(ADMIN, EMPLOYE, BORNE, PERIODE);

        List<JournalEntrepriseResponse> contenu = page.contenu();
        assertThat(contenu).extracting(JournalEntrepriseResponse::acteur)
                .containsExactly("Système", "Awa Admin", "Eric Employe", "Awa Admin", "Awa Admin");
        assertThat(contenu).extracting(JournalEntrepriseResponse::cible)
                .containsExactly("Eric Employe", "Eric Employe", "Borne", null, null);
        assertThat(contenu).extracting(JournalEntrepriseResponse::categorie)
                .containsExactly(CategorieJournal.CONNEXIONS, CategorieJournal.COMPTES, CategorieJournal.POINTAGES,
                        CategorieJournal.CONGES, CategorieJournal.CALENDRIER);
        assertThat(contenu.getFirst().adresseIp()).isEqualTo("203.0.113.7");
        assertThat(contenu.getFirst().details()).isEqualTo("détail 1");
    }

    @Test
    void unCompteDUneAutreEntrepriseNEstJamaisNomme() {
        renvoyer(List.of(ligne(1L, ActionAudit.PROFIL_MODIFIE, EMPLOYE_DE_B, EMPLOYE_DE_B)));
        // defense en profondeur : meme si le depot renvoyait un compte de B, son nom ne serait pas affiche
        when(utilisateurs.findAllById(any())).thenReturn(List.of(
                utilisateur(EMPLOYE_DE_B, ENTREPRISE_B, Role.EMPLOYE, "Bob", "Autre")));

        JournalEntrepriseResponse entree = dansA(() -> service.consulter(0, 50, null, null, null)).contenu().getFirst();

        assertThat(entree.acteur()).isEqualTo("Compte inconnu");
        assertThat(entree.cible()).isNull();
    }

    @Test
    void unePageVideNeChargeAucunUtilisateur() {
        renvoyer(List.of());

        PageResponse<JournalEntrepriseResponse> page = dansA(() -> service.consulter(2, 10, null, null, null));

        assertThat(page.contenu()).isEmpty();
        verifyNoInteractions(utilisateurs);
    }

    // ------------------------------------------------------------------ outils

    private <T> T dansA(java.util.function.Supplier<T> action) {
        return ContexteEntreprise.executerPour(ENTREPRISE_A, action);
    }

    private void renvoyer(List<JournalAudit> lignes) {
        when(journal.findByEntrepriseIdAndActionInAndHorodatageGreaterThanEqualAndHorodatageLessThan(
                any(), anyCollection(), any(), any(), any()))
                .thenAnswer(appel -> {
                    Pageable pageable = appel.getArgument(4);
                    Page<JournalAudit> page = new PageImpl<>(lignes, pageable, lignes.size());
                    return page;
                });
    }

    private static JournalAudit ligne(Long id, ActionAudit action, UUID acteur, UUID cible) {
        JournalAudit j = new JournalAudit();
        j.setId(id);
        j.setHorodatage(Instant.parse("2026-11-04T08:00:00Z").minusSeconds(id));
        j.setEntrepriseId(ENTREPRISE_A);
        j.setAction(action);
        j.setActeurId(acteur);
        j.setCibleId(cible);
        j.setAdresseIp("203.0.113.7");
        j.setDetails("détail " + id);
        return j;
    }

    private static Utilisateur utilisateur(UUID id, UUID entreprise, Role role, String prenom, String nom) {
        Utilisateur u = new Utilisateur();
        u.setId(id);
        u.setRole(role);
        u.setPrenom(prenom);
        u.setNom(nom);
        ReflectionTestUtils.setField(u, "entrepriseId", entreprise);
        return u;
    }
}
