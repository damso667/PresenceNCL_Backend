package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Creation de l'entreprise historique, rattachement de l'audit sans entreprise et verrou de transition
 * « une seule entreprise » (sans base de donnees).
 */
class InitialisationEntrepriseTest {

    private static final UUID HISTORIQUE = UUID.fromString("33333333-3333-3333-3333-333333333333");

    private final EntrepriseRepository repository = mock(EntrepriseRepository.class);
    private final JournalAuditRepository journalAuditRepository = mock(JournalAuditRepository.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final BootstrapProperties props = new BootstrapProperties(null, null, null, null, " ncl ");
    private final InitialisationEntreprise initialisation =
            new InitialisationEntreprise(repository, journalAuditRepository, props, transactionTemplate);
    private final UUID[] contexteDansLaTransaction = new UUID[1];
    private final UUID[] contexteAuRattachement = new UUID[1];

    @BeforeEach
    void transactionImmediate() {
        when(transactionTemplate.execute(any())).thenAnswer(appel -> {
            contexteDansLaTransaction[0] = ContexteEntreprise.courante();
            TransactionCallback<?> action = appel.getArgument(0);
            return action.doInTransaction(null);
        });
        when(journalAuditRepository.rattacherLignesSansEntreprise(any())).thenAnswer(appel -> {
            contexteAuRattachement[0] = ContexteEntreprise.courante();
            return 4;
        });
    }

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void baseVideCreeLEntrepriseHistoriqueEnModeRacine() {
        when(repository.count()).thenReturn(0L);
        when(repository.save(any())).thenAnswer(appel -> {
            Entreprise sauvee = appel.getArgument(0);
            ReflectionTestUtils.setField(sauvee, "id", HISTORIQUE);
            return sauvee;
        });

        initialisation.run(null);

        ArgumentCaptor<Entreprise> creee = ArgumentCaptor.forClass(Entreprise.class);
        verify(repository).save(creee.capture());
        assertThat(creee.getValue().getCode()).isEqualTo("NCL");
        assertThat(creee.getValue().getNom()).isEqualTo("PresenceNCL");
        assertThat(creee.getValue().getFuseauHoraire()).isEqualTo("Africa/Douala");
        assertThat(creee.getValue().getToleranceRetardMinutes()).isZero();
        assertThat(creee.getValue().getStatut()).isEqualTo(StatutEntreprise.ACTIVE);
        assertThat(contexteDansLaTransaction[0]).isEqualTo(ContexteEntreprise.RACINE);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
        verify(journalAuditRepository).rattacherLignesSansEntreprise(HISTORIQUE);
    }

    @Test
    void entrepriseDejaPresenteRienNEstCreeEtLAuditEstRattache() {
        when(repository.count()).thenReturn(1L);
        when(repository.findByCode("NCL")).thenReturn(Optional.of(entreprise(HISTORIQUE)));
        when(repository.findAll()).thenReturn(List.of(entreprise(HISTORIQUE)));

        initialisation.run(null);

        verify(repository, never()).save(any());
        verify(journalAuditRepository).rattacherLignesSansEntreprise(HISTORIQUE);
        // meme transaction, en mode racine
        assertThat(contexteAuRattachement[0]).isEqualTo(ContexteEntreprise.RACINE);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void autreCodeRienNEstCreeMaisLEntrepriseUniqueRecoitLAudit() {
        UUID autre = UUID.fromString("44444444-4444-4444-4444-444444444444");
        when(repository.count()).thenReturn(1L);
        when(repository.findByCode("NCL")).thenReturn(Optional.empty());
        when(repository.findAll()).thenReturn(List.of(entreprise(autre)));

        initialisation.run(null);

        verify(repository, never()).save(any());
        verify(journalAuditRepository).rattacherLignesSansEntreprise(autre);
    }

    @Test
    void plusieursEntreprisesRefusentLeDemarrage() {
        when(repository.count()).thenReturn(2L);

        assertThatThrownBy(() -> initialisation.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Plusieurs entreprises détectées : cette version ne gère qu'une entreprise ; "
                        + "le module 2 (code entreprise, QR par entreprise) est requis");
        verify(repository, never()).save(any());
        verify(journalAuditRepository, never()).rattacherLignesSansEntreprise(any());
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    private static Entreprise entreprise(UUID id) {
        Entreprise e = new Entreprise();
        ReflectionTestUtils.setField(e, "id", id);
        e.setCode("NCL");
        return e;
    }
}
