package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.plateforme.StatistiquesEntrepriseResponse;
import com.example.presencencl_backend.dto.plateforme.StatistiquesPlateformeResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.enumerate.TypePointage;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.ComptageJour;
import com.example.presencencl_backend.repository.ConvocationRepository;
import com.example.presencencl_backend.repository.DebutSuivi;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.JourFerieRepository;
import com.example.presencencl_backend.repository.PointageRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Statistiques de la console plateforme (sans Spring ni base) : bornes de la periode, jours vides remplis a 0,
 * calcul du taux et des attendus, lecture dans le contexte de chaque entreprise.
 */
class PlateformeStatistiquesServiceTest {

    private static final UUID DEMO1 = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID DEMO2 = UUID.fromString("66666666-6666-6666-6666-666666666666");
    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");

    private final EntrepriseRepository entrepriseRepository = mock(EntrepriseRepository.class);
    private final UtilisateurRepository utilisateurRepository = mock(UtilisateurRepository.class);
    private final PointageRepository pointageRepository = mock(PointageRepository.class);
    private final ConvocationRepository convocationRepository = mock(ConvocationRepository.class);
    private final HoraireJourRepository horaireJourRepository = mock(HoraireJourRepository.class);
    private final JourFerieRepository jourFerieRepository = mock(JourFerieRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final PlateformeStatistiquesService service = new PlateformeStatistiquesService(entrepriseRepository,
            utilisateurRepository, pointageRepository, convocationRepository, horaireJourRepository,
            jourFerieRepository, transactions);

    {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }

    @AfterEach
    void contexteRendu() {
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    // ------------------------------------------------------------------ bornes

    @Test
    void laPeriodeEstBorneeEntre7Et90Jours() {
        assertThat(PlateformeStatistiquesService.validerJours(7)).isEqualTo(7);
        assertThat(PlateformeStatistiquesService.validerJours(90)).isEqualTo(90);
        for (int jours : new int[]{0, 6, 91, -3}) {
            assertThatThrownBy(() -> PlateformeStatistiquesService.validerJours(jours))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getCode()).isEqualTo(CodeErreur.VALIDATION));
        }
    }

    @Test
    void uneDureeHorsBornesEstRefuseeAvantToutAccesAuxDonnees() {
        assertThatThrownBy(() -> service.entreprise(DEMO1, 120)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.plateforme(3)).isInstanceOf(ApiException.class);
        verifyNoInteractions(entrepriseRepository, pointageRepository);
    }

    @Test
    void uneEntrepriseInconnueDonne404() {
        when(entrepriseRepository.findById(DEMO1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.entreprise(DEMO1, 30))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(CodeErreur.ENTREPRISE_INTROUVABLE));
    }

    // ------------------------------------------------------------------ calculs

    @Test
    void leTauxEstUnPourcentageArrondiEtPlafonne() {
        assertThat(PlateformeStatistiquesService.taux(0, 0)).isZero();
        assertThat(PlateformeStatistiquesService.taux(3, 0)).isZero();
        assertThat(PlateformeStatistiquesService.taux(2, 3)).isEqualTo(66.7);
        assertThat(PlateformeStatistiquesService.taux(4, 4)).isEqualTo(100.0);
        assertThat(PlateformeStatistiquesService.taux(5, 4)).as("plafonné").isEqualTo(100.0);
    }

    @Test
    void lesJoursSansDonneesSontRemplisAZero() {
        LocalDate debut = LocalDate.of(2026, 10, 1);
        LocalDate fin = LocalDate.of(2026, 10, 7);
        List<StatistiquesEntrepriseResponse.Jour> jours = PlateformeStatistiquesService.construireJours(debut, fin,
                Map.of(LocalDate.of(2026, 10, 3), 6L), Map.of(LocalDate.of(2026, 10, 3), 3L), date -> 4L);

        assertThat(jours).hasSize(7);
        assertThat(jours.getFirst().date()).isEqualTo(debut);
        assertThat(jours.getLast().date()).isEqualTo(fin);
        assertThat(jours.get(2)).isEqualTo(new StatistiquesEntrepriseResponse.Jour(
                LocalDate.of(2026, 10, 3), 6, 3, 4, 75.0));
        assertThat(jours.get(0)).isEqualTo(new StatistiquesEntrepriseResponse.Jour(debut, 0, 0, 4, 0.0));
    }

    @Test
    void lesAttendusSuiventLeTypeDeJourLesFeriesEtLeDebutDuSuivi() {
        LocalDate jour = LocalDate.of(2026, 10, 14);
        List<LocalDate> debuts = List.of(LocalDate.of(2026, 1, 1), jour, jour.plusDays(1));

        assertThat(PlateformeStatistiquesService.attendus(TypeJour.TRAVAILLE, false, 0, debuts, jour))
                .as("embauché le lendemain : pas encore suivi").isEqualTo(2);
        assertThat(PlateformeStatistiquesService.attendus(TypeJour.TRAVAILLE, true, 0, debuts, jour)).isZero();
        assertThat(PlateformeStatistiquesService.attendus(TypeJour.REPOS, false, 5, debuts, jour)).isZero();
        assertThat(PlateformeStatistiquesService.attendus(null, false, 5, debuts, jour)).isZero();
        assertThat(PlateformeStatistiquesService.attendus(TypeJour.SUR_CONVOCATION, false, 1, debuts, jour)).isEqualTo(1);
    }

    @Test
    void leDebutDuSuiviEstLaPlusTardiveDesDeuxDates() {
        Instant creation = LocalDate.of(2026, 3, 10).atStartOfDay(DOUALA).plusHours(9).toInstant();
        assertThat(new DebutSuivi(LocalDate.of(2026, 2, 1), creation).debut(DOUALA)).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(new DebutSuivi(LocalDate.of(2026, 4, 1), creation).debut(DOUALA)).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(new DebutSuivi(null, creation).debut(DOUALA)).isEqualTo(LocalDate.of(2026, 3, 10));
    }

    // ------------------------------------------------------------------ lecture dans le contexte

    @Test
    void lesStatistiquesDUneEntrepriseSontLuesDansSonContexte() {
        when(entrepriseRepository.findById(DEMO1)).thenReturn(Optional.of(entreprise(DEMO1, StatutEntreprise.ACTIVE)));
        LocalDate aujourdhui = LocalDate.now(DOUALA);
        List<UUID> contextes = new ArrayList<>();
        when(pointageRepository.compterParJour(any(), any())).thenAnswer(appel -> {
            contextes.add(ContexteEntreprise.courante());
            return List.of(new ComptageJour(aujourdhui, 8L));
        });
        when(pointageRepository.compterComptesParJour(TypePointage.ENTREE, Role.EMPLOYE,
                aujourdhui.minusDays(6), aujourdhui)).thenReturn(List.of(new ComptageJour(aujourdhui, 4L)));
        when(convocationRepository.compterConvoquesParJour(any(), any(), any())).thenReturn(List.of());
        when(jourFerieRepository.findByActifTrueAndDateBetweenOrderByDateAsc(any(), any())).thenReturn(List.<JourFerie>of());
        List<HoraireJour> horaires = new ArrayList<>();
        for (JourSemaine jour : JourSemaine.values()) {
            HoraireJour h = new HoraireJour();
            h.setJour(jour);
            h.setTypeJour(TypeJour.TRAVAILLE);
            horaires.add(h);
        }
        when(horaireJourRepository.findAll()).thenReturn(horaires);
        when(utilisateurRepository.debutsSuiviActifs(Role.EMPLOYE)).thenReturn(List.of(
                new DebutSuivi(LocalDate.of(2025, 1, 1), Instant.parse("2025-01-01T00:00:00Z")),
                new DebutSuivi(null, Instant.parse("2025-01-01T00:00:00Z")),
                new DebutSuivi(null, Instant.parse("2025-01-01T00:00:00Z")),
                new DebutSuivi(null, Instant.parse("2025-01-01T00:00:00Z")),
                new DebutSuivi(null, Instant.parse("2025-01-01T00:00:00Z"))));

        StatistiquesEntrepriseResponse reponse = service.entreprise(DEMO1, 7);

        assertThat(contextes).containsExactly(DEMO1);
        assertThat(reponse.entrepriseId()).isEqualTo(DEMO1);
        assertThat(reponse.debut()).isEqualTo(aujourdhui.minusDays(6));
        assertThat(reponse.fin()).isEqualTo(aujourdhui);
        assertThat(reponse.jours()).hasSize(7);
        assertThat(reponse.jours().getLast())
                .isEqualTo(new StatistiquesEntrepriseResponse.Jour(aujourdhui, 8, 4, 5, 80.0));
        assertThat(reponse.jours().getFirst().pointages()).isZero();
    }

    @Test
    void laVueGlobaleAdditionneLesEntreprisesLuesChacuneDansSonContexte() {
        when(entrepriseRepository.findAll()).thenReturn(List.of(
                entreprise(DEMO1, StatutEntreprise.ACTIVE), entreprise(DEMO2, StatutEntreprise.SUSPENDUE)));
        LocalDate aujourdhui = LocalDate.now(DOUALA);
        List<UUID> contextes = new ArrayList<>();
        when(pointageRepository.compterParJour(any(), any())).thenAnswer(appel -> {
            UUID courante = ContexteEntreprise.courante();
            contextes.add(courante);
            return List.of(new ComptageJour(aujourdhui, DEMO1.equals(courante) ? 3L : 2L));
        });
        when(utilisateurRepository.countByRoleAndActifTrue(Role.EMPLOYE)).thenAnswer(appel ->
                DEMO1.equals(ContexteEntreprise.courante()) ? 10L : 4L);

        StatistiquesPlateformeResponse reponse = service.plateforme(30);

        assertThat(contextes).containsExactly(DEMO1, DEMO2);
        assertThat(reponse.jours()).hasSize(30);
        assertThat(reponse.jours().getLast()).isEqualTo(new StatistiquesPlateformeResponse.Jour(aujourdhui, 5));
        assertThat(reponse.jours().getFirst().pointages()).isZero();
        assertThat(reponse.entreprisesActives()).isEqualTo(1);
        assertThat(reponse.entreprisesSuspendues()).isEqualTo(1);
        assertThat(reponse.employesActifs()).isEqualTo(14);
    }

    private static Entreprise entreprise(UUID id, StatutEntreprise statut) {
        Entreprise e = new Entreprise();
        ReflectionTestUtils.setField(e, "id", id);
        e.setCode("C-" + id.toString().substring(0, 4));
        e.setFuseauHoraire("Africa/Douala");
        e.setStatut(statut);
        return e;
    }
}
