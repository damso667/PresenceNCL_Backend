package com.example.presencencl_backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calcul des jours feries officiels du Cameroun (sans base de donnees).
 */
class JoursFeriesCamerounServiceTest {

    @ParameterizedTest(name = "Paques {0} = {1}")
    @CsvSource({
            "2024, 2024-03-31",
            "2025, 2025-04-20",
            "2026, 2026-04-05",
            "2027, 2027-03-28",
            "2028, 2028-04-16",
            "2038, 2038-04-25"   // Paques le plus tardif possible
    })
    void dimancheDePaques(int annee, LocalDate attendu) {
        assertThat(JoursFeriesCamerounService.dimancheDePaques(annee)).isEqualTo(attendu);
    }

    @Test
    void joursOfficiels2026() {
        Map<String, LocalDate> jours = JoursFeriesCamerounService.pour(2026).stream()
                .collect(Collectors.toMap(JoursFeriesCamerounService.JourOfficiel::code,
                        JoursFeriesCamerounService.JourOfficiel::date));

        assertThat(jours).hasSize(8);
        assertThat(jours).containsEntry("JOUR_AN", LocalDate.of(2026, 1, 1))
                .containsEntry("FETE_JEUNESSE", LocalDate.of(2026, 2, 11))
                .containsEntry("VENDREDI_SAINT", LocalDate.of(2026, 4, 3))
                .containsEntry("FETE_TRAVAIL", LocalDate.of(2026, 5, 1))
                .containsEntry("FETE_NATIONALE", LocalDate.of(2026, 5, 20))
                .containsEntry("ASCENSION", LocalDate.of(2026, 5, 14))
                .containsEntry("ASSOMPTION", LocalDate.of(2026, 8, 15))
                .containsEntry("NOEL", LocalDate.of(2026, 12, 25));
    }

    @Test
    void lAscensionPeutTomberUnJourDejaFerie() {
        assertThat(dateDe(2004, "ASCENSION")).isEqualTo(LocalDate.of(2004, 5, 20)); // = Fete nationale
        assertThat(dateDe(2008, "ASCENSION")).isEqualTo(LocalDate.of(2008, 5, 1));  // = Fete du Travail
    }

    @Test
    void seuleLAscensionPeutCoinciderAvecUnAutreJour() {
        for (int annee = 2000; annee <= 2100; annee++) {
            var jours = JoursFeriesCamerounService.pour(annee);
            for (var a : jours) {
                for (var b : jours) {
                    if (a != b && a.date().equals(b.date())) {
                        assertThat(a.code().equals("ASCENSION") || b.code().equals("ASCENSION"))
                                .as("%d : %s / %s", annee, a.code(), b.code()).isTrue();
                    }
                }
            }
        }
    }

    private static LocalDate dateDe(int annee, String code) {
        return JoursFeriesCamerounService.pour(annee).stream()
                .filter(j -> j.code().equals(code)).findFirst().orElseThrow().date();
    }
}
