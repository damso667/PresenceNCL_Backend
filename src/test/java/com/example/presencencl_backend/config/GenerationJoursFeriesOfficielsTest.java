package com.example.presencencl_backend.config;

import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.dto.calendrier.JourFerieResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.service.JoursFeriesOfficielsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Generation des jours feries officiels de toutes les entreprises (demarrage et planification), sans Spring ni base :
 * chaque generation doit s'executer dans le contexte de SON entreprise, jamais en mode racine.
 */
class GenerationJoursFeriesOfficielsTest {

    private static final UUID CM_ACTIVE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID CM_SUSPENDUE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SN_ACTIVE = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID CM_EN_PANNE = UUID.fromString("44444444-4444-4444-4444-444444444444");

    private final EntrepriseRepository entrepriseRepository = mock(EntrepriseRepository.class);
    private final JoursFeriesOfficielsService joursFeries = mock(JoursFeriesOfficielsService.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final GenerationJoursFeriesOfficiels job =
            new GenerationJoursFeriesOfficiels(entrepriseRepository, joursFeries, transactions);

    /** Contexte courant au moment de chaque generation. */
    private final List<UUID> contextes = new ArrayList<>();

    {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(joursFeries.generer(isNull(), anyInt(), any())).thenAnswer(appel -> {
            UUID contexte = ContexteEntreprise.courante();
            contextes.add(contexte);
            if (CM_EN_PANNE.equals(contexte)) {
                throw new IllegalStateException("panne simulée");
            }
            JourFerieResponse jour = mock(JourFerieResponse.class);
            return new GenerationJoursFeriesResponse(appel.getArgument(1), List.of(jour), List.of());
        });
    }

    @AfterEach
    void contexteToujoursRendu() {
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void genereAnneeCouranteEtSuivanteDansLeContexteDeChaqueEntrepriseActive() {
        when(entrepriseRepository.findAll()).thenReturn(List.of(
                entreprise(CM_ACTIVE, null, StatutEntreprise.ACTIVE),
                entreprise(CM_SUSPENDUE, "CM", StatutEntreprise.SUSPENDUE),
                entreprise(SN_ACTIVE, "SN", StatutEntreprise.ACTIVE)));

        int crees = job.genererPourToutesLesEntreprises();

        int annee = LocalDate.now(ZoneId.of("Africa/Douala")).getYear();
        verify(joursFeries).generer(null, annee, "CM");
        verify(joursFeries).generer(null, annee + 1, "CM");
        assertThat(contextes).containsExactly(CM_ACTIVE, CM_ACTIVE);
        assertThat(crees).isEqualTo(2);
        verify(joursFeries, never()).generer(isNull(), anyInt(), eq("SN"));
    }

    @Test
    void lEchecDUneEntrepriseNEmpechePasLesSuivantes() {
        when(entrepriseRepository.findAll()).thenReturn(List.of(
                entreprise(CM_EN_PANNE, "CM", StatutEntreprise.ACTIVE),
                entreprise(CM_ACTIVE, "CM", StatutEntreprise.ACTIVE)));

        int crees = job.genererPourToutesLesEntreprises();

        assertThat(contextes).containsExactly(CM_EN_PANNE, CM_ACTIVE, CM_ACTIVE);
        assertThat(crees).isEqualTo(2);
    }

    @Test
    void leDemarrageEtLaPlanificationLancentLaMemeGeneration() {
        when(entrepriseRepository.findAll()).thenReturn(List.of(entreprise(CM_ACTIVE, "CM", StatutEntreprise.ACTIVE)));

        job.run(null);
        job.planifiee();

        assertThat(contextes).hasSize(4).containsOnly(CM_ACTIVE);
    }

    private static Entreprise entreprise(UUID id, String pays, StatutEntreprise statut) {
        Entreprise e = new Entreprise();
        ReflectionTestUtils.setField(e, "id", id);
        e.setCode("E-" + id.toString().substring(0, 4));
        e.setFuseauHoraire("Africa/Douala");
        e.setPays(pays);
        e.setStatut(statut);
        return e;
    }
}
