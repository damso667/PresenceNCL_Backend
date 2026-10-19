package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.parametres.EvaluationHoraire;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.entity.ParametresEntreprise;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.enumerate.TypePointage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Regles horaires avec les valeurs par defaut de l'entreprise (sans base de donnees).
 */
class RegleHoraireServiceTest {

    /** Lundi 19 octobre 2026 / samedi 24 / dimanche 25. */
    private static final LocalDate LUNDI = LocalDate.of(2026, 10, 19);
    private static final LocalDate SAMEDI = LocalDate.of(2026, 10, 24);
    private static final LocalDate DIMANCHE = LocalDate.of(2026, 10, 25);

    private final ParametresService parametresService = mock(ParametresService.class);
    private final RegleHoraireService service = new RegleHoraireService(parametresService);
    private final ParametresEntreprise parametres = new ParametresEntreprise();

    @BeforeEach
    void horairesParDefaut() {
        parametres.setToleranceRetardMinutes(0);
        when(parametresService.parametres()).thenReturn(parametres);
        when(parametresService.horaire(any())).thenAnswer(appel -> switch ((JourSemaine) appel.getArgument(0)) {
            case SAMEDI -> horaire(TypeJour.SUR_CONVOCATION, "08:30", "13:30", null, null, null);
            case DIMANCHE -> new HoraireJour(JourSemaine.DIMANCHE, TypeJour.REPOS);
            default -> horaire(TypeJour.TRAVAILLE, "08:30", "18:30", "12:30", "14:30", "14:30");
        });
    }

    @ParameterizedTest(name = "lundi arrivee {0} -> {1} ({2} min)")
    @CsvSource({
            "07:45, EN_AVANCE,       45",
            "08:29, EN_AVANCE,       1",
            "08:30, A_L_HEURE,       0",
            "08:31, EN_RETARD,       1",
            "12:45, EN_RETARD,       255",  // pendant la pause : entree encore autorisee
            "14:30, EN_RETARD,       360",  // pile a la limite : encore autorise
            "14:31, ARRIVEE_REFUSEE, 361"
    })
    void arriveeEnSemaine(String heure, StatutHoraire attendu, long minutes) {
        EvaluationHoraire e = service.evaluer(LUNDI, LocalTime.parse(heure), TypePointage.ENTREE);
        assertThat(e.statut()).isEqualTo(attendu);
        assertThat(e.minutes()).isEqualTo(minutes);
    }

    @Test
    void lesSecondesSontIgnorees() {
        EvaluationHoraire e = service.evaluer(LUNDI, LocalTime.of(8, 30, 59), TypePointage.ENTREE);
        assertThat(e.statut()).isEqualTo(StatutHoraire.A_L_HEURE);
    }

    @Test
    void toleranceDeQuinzeMinutes() {
        parametres.setToleranceRetardMinutes(15);
        assertThat(service.evaluer(LUNDI, LocalTime.of(8, 45), TypePointage.ENTREE).statut())
                .isEqualTo(StatutHoraire.A_L_HEURE);
        EvaluationHoraire retard = service.evaluer(LUNDI, LocalTime.of(8, 46), TypePointage.ENTREE);
        assertThat(retard.statut()).isEqualTo(StatutHoraire.EN_RETARD);
        assertThat(retard.minutes()).isEqualTo(16); // le retard est compte depuis 08:30, pas depuis la fin de la tolerance
    }

    @ParameterizedTest(name = "lundi depart {0} -> {1} ({2} min)")
    @CsvSource({
            "17:00, DEPART_ANTICIPE,  90",
            "18:30, DEPART_A_L_HEURE, 0",
            "19:10, DEPART_A_L_HEURE, 40"
    })
    void departEnSemaine(String heure, StatutHoraire attendu, long minutes) {
        EvaluationHoraire e = service.evaluer(LUNDI, LocalTime.parse(heure), TypePointage.SORTIE);
        assertThat(e.statut()).isEqualTo(attendu);
        assertThat(e.minutes()).isEqualTo(minutes);
    }

    @Test
    void samediSurConvocationSansLimiteSaisie() {
        assertThat(service.evaluer(SAMEDI, LocalTime.of(9, 0), TypePointage.ENTREE).statut())
                .isEqualTo(StatutHoraire.EN_RETARD);
        // sans heure limite saisie, l'arrivee est refusee apres l'heure de fin (13:30)
        assertThat(service.evaluer(SAMEDI, LocalTime.of(13, 31), TypePointage.ENTREE).statut())
                .isEqualTo(StatutHoraire.ARRIVEE_REFUSEE);
        EvaluationHoraire e = service.evaluer(SAMEDI, LocalTime.of(8, 30), TypePointage.ENTREE);
        assertThat(e.typeJour()).isEqualTo(TypeJour.SUR_CONVOCATION);
        assertThat(e.explication()).contains("sur convocation");
    }

    @Test
    void dimancheJourDeRepos() {
        EvaluationHoraire e = service.evaluer(DIMANCHE, LocalTime.of(10, 0), TypePointage.ENTREE);
        assertThat(e.statut()).isEqualTo(StatutHoraire.JOUR_NON_TRAVAILLE);
    }

    private static HoraireJour horaire(TypeJour type, String debut, String fin, String pauseDebut, String pauseFin,
                                       String limite) {
        HoraireJour h = new HoraireJour(JourSemaine.LUNDI, type);
        h.setHeureDebut(LocalTime.parse(debut));
        h.setHeureFin(LocalTime.parse(fin));
        h.setPauseDebut(pauseDebut == null ? null : LocalTime.parse(pauseDebut));
        h.setPauseFin(pauseFin == null ? null : LocalTime.parse(pauseFin));
        h.setHeureLimiteArrivee(limite == null ? null : LocalTime.parse(limite));
        return h;
    }
}
