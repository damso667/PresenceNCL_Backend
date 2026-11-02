package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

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
 * Creation de l'entreprise historique et verrou de transition « une seule entreprise » (sans base de donnees).
 */
class InitialisationEntrepriseTest {

    private final EntrepriseRepository repository = mock(EntrepriseRepository.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final BootstrapProperties props = new BootstrapProperties(null, null, null, null, " ncl ");
    private final InitialisationEntreprise initialisation =
            new InitialisationEntreprise(repository, props, transactionTemplate);
    private final UUID[] contexteDansLaTransaction = new UUID[1];

    @BeforeEach
    void transactionImmediate() {
        when(transactionTemplate.execute(any())).thenAnswer(appel -> {
            contexteDansLaTransaction[0] = ContexteEntreprise.courante();
            TransactionCallback<?> action = appel.getArgument(0);
            return action.doInTransaction(null);
        });
    }

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void baseVideCreeLEntrepriseHistoriqueEnModeRacine() {
        when(repository.count()).thenReturn(0L);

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
    }

    @Test
    void entrepriseDejaPresenteRienNEstCree() {
        when(repository.count()).thenReturn(1L);
        when(repository.findByCode("NCL")).thenReturn(Optional.of(new Entreprise()));

        initialisation.run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void autreCodeRienNEstCree() {
        when(repository.count()).thenReturn(1L);
        when(repository.findByCode("NCL")).thenReturn(Optional.empty());

        initialisation.run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void plusieursEntreprisesRefusentLeDemarrage() {
        when(repository.count()).thenReturn(2L);

        assertThatThrownBy(() -> initialisation.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Plusieurs entreprises détectées : cette version ne gère qu'une entreprise ; "
                        + "le module 2 (code entreprise, QR par entreprise) est requis");
        verify(repository, never()).save(any());
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }
}
