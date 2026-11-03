package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.LimitationConnexionProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Limitation des echecs de connexion en memoire : seuils par IP et par identifiant, fenetre fixe,
 * remise a zero au succes, memoire bornee (sans Spring, horloge simulee).
 */
class LimiteurConnexionTest {

    private static final String IP = "203.0.113.7";

    private final HorlogeReglable horloge = new HorlogeReglable(Instant.parse("2026-11-02T08:00:00Z"));

    @Test
    void bloqueLIdentifiantApresSonSeuil() {
        LimiteurConnexion limiteur = limiteur(true, 30, 3, 100);
        for (int i = 0; i < 3; i++) {
            assertThat(limiteur.estBloque(IP, "NCL", "jean@ncl.cm")).isFalse();
            limiteur.enregistrerEchec(IP, "NCL", "jean@ncl.cm");
        }
        assertThat(limiteur.estBloque(IP, "NCL", "jean@ncl.cm")).isTrue();
        // casse et espaces de l'identifiant et du code ignores
        assertThat(limiteur.estBloque("198.51.100.1", " ncl ", " JEAN@ncl.cm ")).isTrue();
        // meme identifiant dans une autre entreprise, ou sans code : cles distinctes
        assertThat(limiteur.estBloque("198.51.100.1", "ABC", "jean@ncl.cm")).isFalse();
        assertThat(limiteur.estBloque("198.51.100.1", null, "jean@ncl.cm")).isFalse();
    }

    @Test
    void bloqueLAdresseIpApresSonSeuilQuelQueSoitLIdentifiant() {
        LimiteurConnexion limiteur = limiteur(true, 4, 100, 100);
        for (int i = 0; i < 4; i++) {
            limiteur.enregistrerEchec(IP, null, "inconnu-" + i);
        }
        assertThat(limiteur.estBloque(IP, null, "autre")).isTrue();
        assertThat(limiteur.estBloque("198.51.100.1", null, "autre")).isFalse();
    }

    @Test
    void laFenetreFixeLibereALaFinEtRepartDeZero() {
        LimiteurConnexion limiteur = limiteur(true, 30, 2, 100);
        limiteur.enregistrerEchec(IP, null, "jean");
        horloge.avancer(Duration.ofMinutes(10));
        limiteur.enregistrerEchec(IP, null, "jean");
        assertThat(limiteur.estBloque(IP, null, "jean")).isTrue();

        // fenetre de 15 min comptee depuis le premier echec
        horloge.avancer(Duration.ofMinutes(5));
        assertThat(limiteur.estBloque(IP, null, "jean")).isFalse();
        limiteur.enregistrerEchec(IP, null, "jean");
        assertThat(limiteur.estBloque(IP, null, "jean")).as("nouvelle fenêtre : 1 échec").isFalse();
    }

    @Test
    void unSuccesRemetLIdentifiantAZeroMaisPasLIp() {
        LimiteurConnexion limiteur = limiteur(true, 2, 2, 100);
        limiteur.enregistrerEchec(IP, "NCL", "jean");
        limiteur.enregistrerEchec(IP, "NCL", "jean");
        limiteur.enregistrerSucces("NCL", "jean");

        assertThat(limiteur.estBloque("198.51.100.1", "NCL", "jean")).isFalse();
        assertThat(limiteur.estBloque(IP, "NCL", "paul")).as("l'IP reste comptée").isTrue();
    }

    @Test
    void inactifNeBloqueJamais() {
        LimiteurConnexion limiteur = limiteur(false, 1, 1, 100);
        limiteur.enregistrerEchec(IP, null, "jean");
        limiteur.enregistrerEchec(IP, null, "jean");
        assertThat(limiteur.estBloque(IP, null, "jean")).isFalse();
        assertThat(limiteur.taille()).isZero();
    }

    @Test
    void tablePleinePurgeLesFenetresTermineesSinonLaissePasser() {
        LimiteurConnexion limiteur = limiteur(true, 1, 1, 4);
        limiteur.enregistrerEchec("ip-1", null, "a"); // 2 entrees
        limiteur.enregistrerEchec("ip-2", null, "b"); // 4 entrees : plein
        assertThat(limiteur.taille()).isEqualTo(4);

        // plein et rien d'expire : le nouvel echec n'est pas compte (on laisse passer)
        limiteur.enregistrerEchec("ip-3", null, "c");
        assertThat(limiteur.estBloque("ip-3", null, "c")).isFalse();
        assertThat(limiteur.taille()).isEqualTo(4);

        // fenetres terminees : purgees, le nouvel echec est compte
        horloge.avancer(Duration.ofMinutes(16));
        limiteur.enregistrerEchec("ip-3", null, "c");
        assertThat(limiteur.estBloque("ip-3", null, "c")).isTrue();
        assertThat(limiteur.taille()).isEqualTo(2);
    }

    @Test
    void lesClesSontNormalisees() {
        assertThat(LimiteurConnexion.cleIp(IP)).isEqualTo("ip:" + IP);
        assertThat(LimiteurConnexion.cleIdentifiant(" ncl ", " Jean@NCL.cm ")).isEqualTo("id:NCL:jean@ncl.cm");
        assertThat(LimiteurConnexion.cleIdentifiant(null, "MAT-01")).isEqualTo("id:-:mat-01");
        assertThat(LimiteurConnexion.cleIdentifiant("", "MAT-01")).isEqualTo("id:-:mat-01");
    }

    private LimiteurConnexion limiteur(boolean active, int parIp, int parIdentifiant, int maxEntrees) {
        return new LimiteurConnexion(
                new LimitationConnexionProperties(active, parIp, parIdentifiant, Duration.ofMinutes(15), maxEntrees),
                horloge);
    }

    /** Horloge de test que l'on fait avancer a la main. */
    private static final class HorlogeReglable extends Clock {
        private Instant maintenant;

        HorlogeReglable(Instant depart) {
            this.maintenant = depart;
        }

        void avancer(Duration duree) {
            maintenant = maintenant.plus(duree);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return maintenant;
        }
    }
}
