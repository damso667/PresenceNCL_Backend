package com.example.presencencl_backend;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.OrigineJourFerie;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.JourFerieRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Demarrage complet de l'application sur la base PostgreSQL jetable de la CI GitHub (jamais sur Supabase).
 * Desactive hors CI : en local, la base de test n'existe pas.
 * Les donnees metier sont lues dans le contexte de l'entreprise historique (NCL).
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@EnabledIfEnvironmentVariable(named = "CI", matches = "true",
        disabledReason = "Nécessite la base PostgreSQL de test de la CI GitHub")
class PresenceNclBackendApplicationTests {

    private static final ZoneId FUSEAU_CAMEROUN = ZoneId.of("Africa/Douala");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntrepriseRepository entrepriseRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private HoraireJourRepository horaireJourRepository;

    @Autowired
    private JourFerieRepository jourFerieRepository;

    @Test
    void demarreSurLaBaseJetableDeLaCi() {
        String base = jdbcTemplate.queryForObject("select current_database()", String.class);
        assertThat(base).isEqualTo("presencencl_test");
    }

    @Test
    void creeLEntrepriseHistorique() {
        Entreprise ncl = historique();
        assertThat(ncl.getFuseauHoraire()).isEqualTo("Africa/Douala");
        assertThat(ncl.getStatut()).isEqualTo(StatutEntreprise.ACTIVE);
    }

    @Test
    void creeLesComptesAdminEtBorneDeTest() {
        UUID ncl = historique().getId();
        assertThat(pourHistorique(() -> utilisateurRepository.findByEmailIgnoreCase("admin@ci.test")))
                .map(Utilisateur::getRole)
                .contains(Role.ADMIN);
        assertThat(pourHistorique(() -> utilisateurRepository.findByEmailIgnoreCase("borne@ci.test")))
                .map(Utilisateur::getRole)
                .contains(Role.BORNE);
        assertThat(pourHistorique(() -> utilisateurRepository.findByEmailIgnoreCase("admin@ci.test")))
                .map(Utilisateur::getEntrepriseId)
                .contains(ncl);
    }

    @Test
    void initialiseLesSeptHorairesDeJour() {
        long horaires = pourHistorique(horaireJourRepository::count);
        assertThat(horaires).isEqualTo(7);
    }

    @Test
    void genereLesJoursFeriesOfficielsDeLAnneeCourante() {
        int annee = LocalDate.now(FUSEAU_CAMEROUN).getYear();
        List<JourFerie> joursFeries = pourHistorique(() -> jourFerieRepository.findByDateBetweenOrderByDateAsc(
                LocalDate.of(annee, 1, 1), LocalDate.of(annee, 12, 31)));

        assertThat(joursFeries).anyMatch(j -> j.getOrigine() == OrigineJourFerie.OFFICIEL);
    }

    private Entreprise historique() {
        return entrepriseRepository.findByCode("NCL").orElseThrow();
    }

    private <T> T pourHistorique(Supplier<T> action) {
        return ContexteEntreprise.executerPour(historique().getId(), action);
    }
}
