package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.plateforme.CreationEntrepriseRequest;
import com.example.presencencl_backend.dto.plateforme.EntrepriseCreeeResponse;
import com.example.presencencl_backend.dto.plateforme.EntreprisePlateformeResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.PointageRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Creation, suspension et consultation des entreprises par la console plateforme (sans Spring ni base).
 * Le gestionnaire de transactions est simule : aucune transaction reelle n'est ouverte, ce qui permet de verifier
 * que les donnees de la nouvelle entreprise sont ecrites DANS son contexte.
 */
class PlateformeEntrepriseServiceTest {

    private static final UUID COMPTE = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID NOUVELLE = UUID.fromString("44444444-4444-4444-4444-444444444444");

    private final EntrepriseRepository entrepriseRepository = mock(EntrepriseRepository.class);
    private final UtilisateurRepository utilisateurRepository = mock(UtilisateurRepository.class);
    private final PointageRepository pointageRepository = mock(PointageRepository.class);
    private final HoraireJourRepository horaireJourRepository = mock(HoraireJourRepository.class);
    private final JoursFeriesOfficielsService joursFeries = mock(JoursFeriesOfficielsService.class);
    private final MotDePasseService motDePasseService = mock(MotDePasseService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final PlateformeEntrepriseService service = new PlateformeEntrepriseService(entrepriseRepository,
            utilisateurRepository, pointageRepository, horaireJourRepository, joursFeries, motDePasseService,
            auditService, transactions);

    /** Entreprise de chaque ligne ecrite pendant l'initialisation (contexte courant au moment de l'ecriture). */
    private final List<UUID> contextesDEcriture = new ArrayList<>();

    {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(motDePasseService.genererTemporaire()).thenReturn("Temp0raireAb");
        when(motDePasseService.hacher(any())).thenReturn("{bcrypt}hash");
        when(entrepriseRepository.saveAndFlush(any())).thenAnswer(appel -> {
            Entreprise e = appel.getArgument(0);
            ReflectionTestUtils.setField(e, "id", NOUVELLE);
            return e;
        });
        when(horaireJourRepository.save(any())).thenAnswer(appel -> {
            contextesDEcriture.add(ContexteEntreprise.courante());
            return appel.getArgument(0);
        });
        when(utilisateurRepository.save(any())).thenAnswer(appel -> {
            contextesDEcriture.add(ContexteEntreprise.courante());
            return appel.getArgument(0);
        });
        when(pointageRepository.dernierHorodatage()).thenReturn(Optional.empty());
        when(utilisateurRepository.derniereConnexion()).thenReturn(Optional.empty());
    }

    @AfterEach
    void contexteToujoursRendu() {
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void creeLEntrepriseEtSesDonneesInitialesDansSonContexte() {
        when(entrepriseRepository.findById(NOUVELLE)).thenAnswer(appel -> Optional.of(entreprise(StatutEntreprise.ACTIVE)));

        EntrepriseCreeeResponse reponse = service.creer(COMPTE, requete(" demo1 ", null, null));

        ArgumentCaptor<Entreprise> creee = ArgumentCaptor.forClass(Entreprise.class);
        verify(entrepriseRepository).saveAndFlush(creee.capture());
        assertThat(creee.getValue().getCode()).isEqualTo("DEMO1");
        assertThat(creee.getValue().getFuseauHoraire()).isEqualTo("Africa/Douala");
        assertThat(creee.getValue().getPays()).isEqualTo("CM");
        assertThat(creee.getValue().getStatut()).isEqualTo(StatutEntreprise.ACTIVE);

        verify(horaireJourRepository, times(7)).save(any(HoraireJour.class));
        verify(joursFeries, times(2)).generer(isNull(), anyInt(), eq("CM"));
        assertThat(contextesDEcriture).hasSize(9).containsOnly(NOUVELLE);

        ArgumentCaptor<Utilisateur> comptes = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurRepository, times(2)).save(comptes.capture());
        Utilisateur admin = comptes.getAllValues().get(0);
        Utilisateur borne = comptes.getAllValues().get(1);
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isDoitChangerMdp()).isTrue();
        assertThat(admin.getEmail()).isEqualTo("admin@demo1.test");
        assertThat(borne.getRole()).isEqualTo(Role.BORNE);
        assertThat(borne.isDoitChangerMdp()).isFalse();
        assertThat(borne.getEmail()).isEqualTo(PlateformeEntrepriseService.EMAIL_BORNE_PAR_DEFAUT);

        assertThat(reponse.admin().motDePasseTemporaire()).isEqualTo("Temp0raireAb");
        assertThat(reponse.borne().motDePasse()).hasSizeGreaterThanOrEqualTo(24);
        assertThat(reponse.entreprise().code()).isEqualTo("DEMO1");
        verify(auditService).enregistrer(eq(ActionAudit.ENTREPRISE_CREEE), eq(COMPTE), eq(NOUVELLE), any());
        verify(entrepriseRepository, never()).deleteById(any());
    }

    @Test
    void codeDejaUtilise409SansRienCreer() {
        when(entrepriseRepository.findByCode("DEMO1")).thenReturn(Optional.of(entreprise(StatutEntreprise.ACTIVE)));

        verifierRefus(() -> service.creer(COMPTE, requete("demo1", null, null)), CodeErreur.CODE_ENTREPRISE_DEJA_UTILISE);

        verify(entrepriseRepository, never()).saveAndFlush(any());
        verifyNoInteractions(horaireJourRepository, utilisateurRepository, joursFeries, auditService);
    }

    @Test
    void codeCreeEnMemeTempsParUnAutre409() {
        doThrow(new DataIntegrityViolationException("ux_entreprise_code")).when(entrepriseRepository).saveAndFlush(any());

        verifierRefus(() -> service.creer(COMPTE, requete("demo1", null, null)), CodeErreur.CODE_ENTREPRISE_DEJA_UTILISE);
        verifyNoInteractions(horaireJourRepository, utilisateurRepository);
    }

    @Test
    void fuseauInconnu400AvantToutAccesALaBase() {
        verifierRefus(() -> service.creer(COMPTE, requete("demo1", "Afrique/Nulle-Part", null)),
                CodeErreur.FUSEAU_HORAIRE_INVALIDE);
        verifyNoInteractions(entrepriseRepository, horaireJourRepository, utilisateurRepository);
    }

    @Test
    void fuseauValideConserve() {
        when(entrepriseRepository.findById(NOUVELLE)).thenAnswer(appel -> Optional.of(entreprise(StatutEntreprise.ACTIVE)));

        service.creer(COMPTE, requete("demo1", " Africa/Lagos ", null));

        ArgumentCaptor<Entreprise> creee = ArgumentCaptor.forClass(Entreprise.class);
        verify(entrepriseRepository).saveAndFlush(creee.capture());
        assertThat(creee.getValue().getFuseauHoraire()).isEqualTo("Africa/Lagos");
    }

    @Test
    void paysSaisiNormaliseEtTransmisALaGeneration() {
        when(entrepriseRepository.findById(NOUVELLE)).thenAnswer(appel -> Optional.of(entreprise(StatutEntreprise.ACTIVE)));

        service.creer(COMPTE, requete("demo1", "Africa/Dakar", " sn ", null));

        ArgumentCaptor<Entreprise> creee = ArgumentCaptor.forClass(Entreprise.class);
        verify(entrepriseRepository).saveAndFlush(creee.capture());
        assertThat(creee.getValue().getPays()).isEqualTo("SN");
        verify(joursFeries, times(2)).generer(isNull(), anyInt(), eq("SN"));
    }

    @Test
    void paysInconnu400AvantToutAccesALaBase() {
        verifierRefus(() -> service.creer(COMPTE, requete("demo1", null, "ZZ", null)), CodeErreur.PAYS_INVALIDE);
        verifierRefus(() -> service.creer(COMPTE, requete("demo1", null, "CMR", null)), CodeErreur.PAYS_INVALIDE);
        verifyNoInteractions(entrepriseRepository, horaireJourRepository, utilisateurRepository, joursFeries);
    }

    @Test
    void memeEmailPourLAdminEtLaBorneRefuse() {
        verifierRefus(() -> service.creer(COMPTE, requete("demo1", null, "ADMIN@demo1.test")),
                CodeErreur.EMAIL_DEJA_UTILISE);
        verifyNoInteractions(entrepriseRepository);
    }

    @Test
    void echecDeLInitialisationSupprimeLEntrepriseEtRelanceLErreur() {
        RuntimeException panne = new IllegalStateException("panne simulée");
        doThrow(panne).when(utilisateurRepository).save(any());

        assertThatThrownBy(() -> service.creer(COMPTE, requete("demo1", null, null))).isSameAs(panne);

        verify(entrepriseRepository).deleteById(NOUVELLE);
        verify(auditService, never()).enregistrer(eq(ActionAudit.ENTREPRISE_CREEE), any(), any(), any());
    }

    @Test
    void suspensionIdempotenteEtJournalisee() {
        Entreprise active = entreprise(StatutEntreprise.ACTIVE);
        when(entrepriseRepository.findById(NOUVELLE)).thenReturn(Optional.of(active));

        EntreprisePlateformeResponse suspendue = service.suspendre(COMPTE, NOUVELLE, " Impayé ");
        service.suspendre(COMPTE, NOUVELLE, "deuxième appel");

        assertThat(suspendue.statut()).isEqualTo(StatutEntreprise.SUSPENDUE);
        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(auditService, times(1)).enregistrer(eq(ActionAudit.ENTREPRISE_SUSPENDUE), eq(COMPTE), eq(NOUVELLE),
                details.capture());
        assertThat(details.getValue()).contains("DEMO1").contains("Impayé");

        service.reactiver(COMPTE, NOUVELLE, null);
        service.reactiver(COMPTE, NOUVELLE, null);
        assertThat(active.getStatut()).isEqualTo(StatutEntreprise.ACTIVE);
        verify(auditService, times(1)).enregistrer(eq(ActionAudit.ENTREPRISE_REACTIVEE), eq(COMPTE), eq(NOUVELLE), any());
    }

    @Test
    void entrepriseIntrouvable404() {
        when(entrepriseRepository.findById(NOUVELLE)).thenReturn(Optional.empty());

        verifierRefus(() -> service.detail(NOUVELLE), CodeErreur.ENTREPRISE_INTROUVABLE);
        verifierRefus(() -> service.suspendre(COMPTE, NOUVELLE, "motif"), CodeErreur.ENTREPRISE_INTROUVABLE);
        verifierRefus(() -> service.reactiver(COMPTE, NOUVELLE, null), CodeErreur.ENTREPRISE_INTROUVABLE);
    }

    @Test
    void lesCompteursSontLusDansLeContexteDeLEntreprise() {
        when(entrepriseRepository.findById(NOUVELLE)).thenReturn(Optional.of(entreprise(StatutEntreprise.ACTIVE)));
        when(utilisateurRepository.countByRoleAndActifTrue(any())).thenAnswer(appel -> {
            assertThat(ContexteEntreprise.courante()).isEqualTo(NOUVELLE);
            return appel.getArgument(0) == Role.EMPLOYE ? 12L : 1L;
        });
        when(pointageRepository.countByDateLocaleBetween(any(), any())).thenReturn(40L);

        EntreprisePlateformeResponse vue = service.detail(NOUVELLE);

        assertThat(vue.utilisateursActifs()).containsEntry(Role.ADMIN, 1L).containsEntry(Role.EMPLOYE, 12L)
                .containsEntry(Role.BORNE, 1L);
        assertThat(vue.pointagesMois()).isEqualTo(40L);
        assertThat(vue.derniereActivite()).isNull();
        assertThat(vue.pays()).as("pays absent en base : Cameroun par defaut").isEqualTo("CM");
    }

    private static CreationEntrepriseRequest requete(String code, String fuseau, String borneEmail) {
        return requete(code, fuseau, null, borneEmail);
    }

    private static CreationEntrepriseRequest requete(String code, String fuseau, String pays, String borneEmail) {
        return new CreationEntrepriseRequest(code, "Démo 1", fuseau, pays,
                new CreationEntrepriseRequest.AdminInitial("Admin", "Démo", " Admin@Demo1.test "), borneEmail);
    }

    private static Entreprise entreprise(StatutEntreprise statut) {
        Entreprise e = new Entreprise();
        ReflectionTestUtils.setField(e, "id", NOUVELLE);
        e.setCode("DEMO1");
        e.setNom("Démo 1");
        e.setFuseauHoraire("Africa/Douala");
        e.setStatut(statut);
        return e;
    }

    private static void verifierRefus(ThrowableAssert.ThrowingCallable appel, CodeErreur code) {
        assertThatThrownBy(appel)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(code));
    }
}
