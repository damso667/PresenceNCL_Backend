package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.repository.ComptePlateformeRepository;
import com.example.presencencl_backend.service.AuditService;
import com.example.presencencl_backend.service.MotDePasseService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Amorcage du compte proprietaire : cree une seule fois, jamais ecrase, refuse un mot de passe trop court sans
 * bloquer le demarrage, ne journalise jamais le mot de passe. Sans Spring ni base ; valeurs factices.
 */
@ExtendWith(OutputCaptureExtension.class)
class InitialisationProprietaireTest {

    private static final String MOT_DE_PASSE = "phrase-de-passe-factice-de-test";

    private final ComptePlateformeRepository repository = mock(ComptePlateformeRepository.class);
    private final MotDePasseService motDePasseService = mock(MotDePasseService.class);
    private final AuditService auditService = mock(AuditService.class);

    @Test
    void creeLeCompteSiLaTableEstVideSansJournaliserLeMotDePasse(CapturedOutput sortie) {
        when(motDePasseService.hacher(MOT_DE_PASSE)).thenReturn("{bcrypt}hash");

        initialisation(" Proprio@Exemple.COM ", MOT_DE_PASSE).creerSiAbsent();

        ArgumentCaptor<ComptePlateforme> cree = ArgumentCaptor.forClass(ComptePlateforme.class);
        verify(repository).save(cree.capture());
        assertThat(cree.getValue().getEmail()).isEqualTo("proprio@exemple.com");
        assertThat(cree.getValue().getMotDePasse()).isEqualTo("{bcrypt}hash");
        assertThat(cree.getValue().isActif()).isTrue();
        verify(auditService).enregistrer(eq(ActionAudit.PLATEFORME_COMPTE_CREE), isNull(), any(), any());
        assertThat(sortie.getAll()).doesNotContain(MOT_DE_PASSE);
    }

    @Test
    void nEcraseJamaisUnCompteExistant() {
        when(repository.count()).thenReturn(1L);

        initialisation("proprio@exemple.com", MOT_DE_PASSE).creerSiAbsent();

        verify(repository, never()).save(any());
        verifyNoInteractions(motDePasseService, auditService);
    }

    @Test
    void variablesAbsentesAvertissementSansCreation(CapturedOutput sortie) {
        initialisation(null, "  ").creerSiAbsent();

        verify(repository, never()).save(any());
        assertThat(sortie.getAll()).contains("APP_PROPRIETAIRE_EMAIL");
    }

    @Test
    void motDePasseTropCourtRefuseSansFaireEchouerLeDemarrage(CapturedOutput sortie) {
        String court = "Court-15-carac.";
        assertThat(court).hasSize(15);

        initialisation("proprio@exemple.com", court).creerSiAbsent();

        verify(repository, never()).save(any());
        verifyNoInteractions(motDePasseService);
        assertThat(sortie.getAll()).contains("16 caractères").doesNotContain(court);
    }

    private InitialisationProprietaire initialisation(String email, String motDePasse) {
        BootstrapProperties props = new BootstrapProperties(null, null, null, null, "NCL", email, motDePasse);
        return new InitialisationProprietaire(props, repository, motDePasseService, auditService,
                mock(TransactionTemplate.class));
    }
}
