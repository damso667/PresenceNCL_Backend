package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Choix du calendrier officiel selon le pays de l'entreprise, et validation du code pays (sans Spring ni base).
 */
class JoursFeriesOfficielsServiceTest {

    private static final UUID ADMIN = UUID.fromString("55555555-5555-5555-5555-555555555555");

    private final EntrepriseService entrepriseService = mock(EntrepriseService.class);
    private final JoursFeriesCamerounService cameroun = mock(JoursFeriesCamerounService.class);
    private final JoursFeriesOfficielsService service = new JoursFeriesOfficielsService(entrepriseService, cameroun);

    @Test
    void camerounDelegueAuCalendrierCamerounais() {
        GenerationJoursFeriesResponse attendu = new GenerationJoursFeriesResponse(2027, List.of(), List.of());
        when(cameroun.generer(ADMIN, 2027)).thenReturn(attendu);

        assertThat(service.generer(ADMIN, 2027, "CM")).isSameAs(attendu);
        assertThat(attendu.calendrierDisponible()).isTrue();
    }

    @Test
    void paysSansCalendrierNeGenereRien() {
        GenerationJoursFeriesResponse resultat = service.generer(ADMIN, 2027, "SN");

        assertThat(resultat.calendrierDisponible()).isFalse();
        assertThat(resultat.crees()).isEmpty();
        assertThat(resultat.ignores()).containsExactly(GenerationJoursFeriesResponse.MESSAGE_CALENDRIER_INDISPONIBLE);
        verifyNoInteractions(cameroun);
    }

    @Test
    void sansPaysPrecisePrendCeluiDeLEntrepriseCouranteCamerounParDefaut() {
        Entreprise sansPays = new Entreprise();
        when(entrepriseService.courante()).thenReturn(sansPays);
        when(cameroun.generer(any(), anyInt())).thenReturn(new GenerationJoursFeriesResponse(2026, List.of(), List.of()));

        service.generer(ADMIN, 2026);

        verify(cameroun).generer(ADMIN, 2026);
    }

    @Test
    void anneeHorsBornesRefuseeQuelQueSoitLePays() {
        assertThatThrownBy(() -> service.generer(ADMIN, 1999, "SN"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.PERIODE_INVALIDE));
        verifyNoInteractions(cameroun);
    }

    @Test
    void calendrierDisponibleSeulementPourLeCameroun() {
        assertThat(JoursFeriesOfficielsService.calendrierDisponible("CM")).isTrue();
        assertThat(JoursFeriesOfficielsService.calendrierDisponible("SN")).isFalse();
        assertThat(JoursFeriesOfficielsService.calendrierDisponible(null)).isFalse();
    }

    @Test
    void validationDuCodePays() {
        assertThat(EntrepriseService.validerPays(null)).isNull();
        assertThat(EntrepriseService.validerPays("  ")).isNull();
        assertThat(EntrepriseService.validerPays(" cm ")).isEqualTo("CM");
        assertThat(EntrepriseService.validerPays("FR")).isEqualTo("FR");
        for (String invalide : List.of("ZZ", "CMR", "C", "C1", "--")) {
            assertThatThrownBy(() -> EntrepriseService.validerPays(invalide))
                    .as(invalide)
                    .isInstanceOf(ApiException.class)
                    .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.PAYS_INVALIDE));
        }
    }

    @Test
    void paysOuDefautLitCamerounPourUneValeurAbsente() {
        Entreprise entreprise = new Entreprise();
        assertThat(entreprise.paysOuDefaut()).isEqualTo("CM");
        entreprise.setPays(" ");
        assertThat(entreprise.paysOuDefaut()).isEqualTo("CM");
        entreprise.setPays("SN");
        assertThat(entreprise.paysOuDefaut()).isEqualTo("SN");
    }
}
