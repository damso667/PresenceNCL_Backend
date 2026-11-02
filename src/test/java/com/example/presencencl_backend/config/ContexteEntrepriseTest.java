package com.example.presencencl_backend.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Contexte d'entreprise du thread et resolveur Hibernate (sans base de donnees).
 */
class ContexteEntrepriseTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private final ResolveurEntrepriseCourante resolveur = new ResolveurEntrepriseCourante();

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void fermeParDefaut() {
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
        assertThat(resolveur.resolveCurrentTenantIdentifier()).isEqualTo(ContexteEntreprise.FERME);
        assertThat(resolveur.isRoot(resolveur.resolveCurrentTenantIdentifier())).isFalse();
        assertThatThrownBy(ContexteEntreprise::exiger).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lesSentinellesSontDistinctes() {
        assertThat(ContexteEntreprise.FERME).isEqualTo(new UUID(0L, 0L));
        assertThat(ContexteEntreprise.RACINE).isEqualTo(new UUID(-1L, -1L));
    }

    @Test
    void definirPuisVider() {
        ContexteEntreprise.definir(A);
        assertThat(ContexteEntreprise.exiger()).isEqualTo(A);
        assertThat(resolveur.resolveCurrentTenantIdentifier()).isEqualTo(A);

        ContexteEntreprise.vider();
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);

        ContexteEntreprise.definir(A);
        ContexteEntreprise.definir(null);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void seulLaRacineEstRacine() {
        assertThat(resolveur.isRoot(ContexteEntreprise.RACINE)).isTrue();
        assertThat(resolveur.isRoot(ContexteEntreprise.FERME)).isFalse();
        assertThat(resolveur.isRoot(A)).isFalse();
        assertThat(resolveur.isRoot(null)).isFalse();
        assertThat(resolveur.validateExistingCurrentSessions()).isFalse();
    }

    @Test
    void modeRacineExplicite() {
        UUID vu = ContexteEntreprise.enModeRacine(ContexteEntreprise::courante);
        assertThat(vu).isEqualTo(ContexteEntreprise.RACINE);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
        assertThatThrownBy(() -> ContexteEntreprise.enModeRacine(ContexteEntreprise::exiger))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void imbricationRestaureLeContextePrecedent() {
        ContexteEntreprise.definir(A);
        UUID[] observe = new UUID[3];
        ContexteEntreprise.executerPour(B, () -> {
            observe[0] = ContexteEntreprise.courante();
            ContexteEntreprise.enModeRacine(() -> {
                observe[1] = ContexteEntreprise.courante();
                return null;
            });
            observe[2] = ContexteEntreprise.courante();
            return null;
        });
        assertThat(observe).containsExactly(B, ContexteEntreprise.RACINE, B);
        assertThat(ContexteEntreprise.courante()).isEqualTo(A);
    }

    @Test
    void restaurationApresException() {
        ContexteEntreprise.definir(A);
        assertThatThrownBy(() -> ContexteEntreprise.executerPour(B, () -> {
            throw new IllegalArgumentException("échec");
        })).isInstanceOf(IllegalArgumentException.class);
        assertThat(ContexteEntreprise.courante()).isEqualTo(A);

        assertThatThrownBy(() -> ContexteEntreprise.enModeRacine(() -> {
            throw new IllegalArgumentException("échec");
        })).isInstanceOf(IllegalArgumentException.class);
        assertThat(ContexteEntreprise.courante()).isEqualTo(A);
    }

    @Test
    void restaurationDuContexteFermeApresExecution() {
        ContexteEntreprise.executerPour(A, () -> null);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void executerPourExigeUneEntreprise() {
        assertThatThrownBy(() -> ContexteEntreprise.executerPour(null, () -> null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void refuseDeChangerDEntrepriseDansUneTransactionOuverte() {
        ContexteEntreprise.definir(A);
        boolean[] executee = new boolean[1];
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> ContexteEntreprise.executerPour(B, () -> executee[0] = true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Contexte d'entreprise modifié dans une transaction déjà ouverte");
            assertThatThrownBy(() -> ContexteEntreprise.enModeRacine(() -> executee[0] = true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Contexte d'entreprise modifié dans une transaction déjà ouverte");
            // verifie avant de changer : le contexte n'a jamais bouge et l'action n'a pas ete lancee
            assertThat(ContexteEntreprise.courante()).isEqualTo(A);
            assertThat(executee[0]).isFalse();
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
        assertThat(ContexteEntreprise.executerPour(B, ContexteEntreprise::courante)).isEqualTo(B);
        assertThat(ContexteEntreprise.courante()).isEqualTo(A);
    }

    @Test
    void seuleUneVraieEntrepriseEstReelle() {
        assertThat(ContexteEntreprise.estEntrepriseReelle(A)).isTrue();
        assertThat(ContexteEntreprise.estEntrepriseReelle(null)).isFalse();
        assertThat(ContexteEntreprise.estEntrepriseReelle(ContexteEntreprise.FERME)).isFalse();
        assertThat(ContexteEntreprise.estEntrepriseReelle(ContexteEntreprise.RACINE)).isFalse();
    }

    @Test
    void leContexteEstPropreAuThread() throws InterruptedException {
        ContexteEntreprise.definir(A);
        UUID[] autreThread = new UUID[1];
        Thread t = new Thread(() -> autreThread[0] = ContexteEntreprise.courante());
        t.start();
        t.join();
        assertThat(autreThread[0]).isEqualTo(ContexteEntreprise.FERME);
    }

    @Test
    void leFiltreVideLeContexteAvantEtApresLaRequete() throws Exception {
        ContexteEntreprise.definir(A); // reste d'une requete precedente sur le meme thread
        UUID[] pendant = new UUID[1];
        new FiltreContexteEntreprise().doFilter(null, null, (req, rep) -> {
            pendant[0] = ContexteEntreprise.courante();
            ContexteEntreprise.definir(B);
        });
        assertThat(pendant[0]).isEqualTo(ContexteEntreprise.FERME);
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }
}
