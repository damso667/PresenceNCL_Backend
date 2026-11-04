package com.example.presencencl_backend.isolation;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.JwtService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Console du proprietaire de la plateforme, de bout en bout : separation stricte des jetons (console / entreprises),
 * creation d'entreprises pretes a l'emploi, suspension, journal. Base PostgreSQL jetable de la CI uniquement
 * (jamais Supabase) : desactive hors CI. Toutes les entreprises creees ici sont supprimees a la fin.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@EnabledIfEnvironmentVariable(named = "CI", matches = "true",
        disabledReason = "Nécessite la base PostgreSQL de test de la CI GitHub")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConsolePlateformeTests {

    /** Valeurs factices de application-test.properties (compte cree au demarrage par InitialisationProprietaire). */
    private static final String EMAIL_PROPRIETAIRE = "proprietaire@ci.test";
    private static final String MOT_DE_PASSE_PROPRIETAIRE = "ProprietaireTestCI-0123456789";

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private JwtService jwtService;
    @Autowired private UtilisateurRepository utilisateurRepository;

    private final String suffixe = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    private final String codeDemo1 = "DEMO1-" + suffixe;
    private final String codeDemo2 = "DEMO2-" + suffixe;
    private final Set<UUID> entreprisesCreees = new LinkedHashSet<>();
    private int compteurIp;
    private String jetonPlateforme;

    @BeforeAll
    void preparer() throws Exception {
        assertThat(jdbcTemplate.queryForObject("select current_database()", String.class))
                .as("ce test ne doit tourner que sur la base jetable de la CI")
                .isEqualTo("presencencl_test");
        jetonPlateforme = connecterPlateforme();
    }

    @AfterEach
    void contexteToujoursRendu() {
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    /** Les classes de test partagent la base : seule l'entreprise historique doit rester a la fin. */
    @AfterAll
    void supprimerLesEntreprisesDeTest() {
        entreprisesCreees.addAll(jdbcTemplate.queryForList(
                "select id from entreprise where code like ?", UUID.class, "DEMO_-" + suffixe));
        for (UUID entreprise : entreprisesCreees) {
            jdbcTemplate.update("delete from refresh_token where utilisateur_id in "
                    + "(select id from utilisateur where entreprise_id = ?)", entreprise);
            jdbcTemplate.update("delete from journal_audit where entreprise_id = ? or cible_id = ?", entreprise, entreprise);
            for (String table : List.of("correction_pointage", "pointage", "convocation", "periode_absence",
                    "horaire_jour", "jour_ferie", "utilisateur")) {
                jdbcTemplate.update("delete from " + table + " where entreprise_id = ?", entreprise);
            }
            jdbcTemplate.update("delete from entreprise where id = ?", entreprise);
        }
        Long restantes = jdbcTemplate.queryForObject("select count(*) from entreprise", Long.class);
        assertThat(restantes).as("seule l'entreprise historique doit rester").isEqualTo(1L);
    }

    // ------------------------------------------------------------------ separation des jetons

    @Test
    void lesJetonsDesEntreprisesSontRefusesParLaConsole() throws Exception {
        UUID ncl = jdbcTemplate.queryForObject("select id from entreprise where code = 'NCL'", UUID.class);
        Utilisateur admin = ContexteEntreprise.executerPour(ncl,
                () -> utilisateurRepository.findByEmailIgnoreCase("admin@ci.test")).orElseThrow();
        Utilisateur borne = ContexteEntreprise.executerPour(ncl,
                () -> utilisateurRepository.findByEmailIgnoreCase("borne@ci.test")).orElseThrow();
        Utilisateur employe = new Utilisateur();
        ReflectionTestUtils.setField(employe, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(employe, "entrepriseId", ncl);
        employe.setRole(Role.EMPLOYE);

        String jetonAdmin = jwtService.generer(admin, null);
        assertThat(statut(get("/api/auth/moi"), jetonAdmin)).as("témoin : le jeton admin est valide").isEqualTo(200);

        for (String jeton : List.of(jetonAdmin, jwtService.generer(borne, null), jwtService.generer(employe, "tel-ci"))) {
            assertThat(statut(get("/api/plateforme/entreprises"), jeton)).isEqualTo(401);
            assertThat(statut(get("/api/plateforme/auth/moi"), jeton)).isEqualTo(401);
            assertThat(statut(get("/api/plateforme/journal"), jeton)).isEqualTo(401);
            assertThat(statut(get("/api/plateforme/statistiques"), jeton)).isEqualTo(401);
            assertThat(statut(get("/api/plateforme/entreprises/" + ncl + "/statistiques"), jeton)).isEqualTo(401);
        }
    }

    @Test
    void unJetonPlateformeEstRefuseParLEspaceDesEntreprises() throws Exception {
        assertThat(statut(get("/api/plateforme/auth/moi"), jetonPlateforme)).as("témoin").isEqualTo(200);

        assertThat(statut(get("/api/admin/utilisateurs"), jetonPlateforme)).isEqualTo(401);
        assertThat(statut(get("/api/borne/qr"), jetonPlateforme)).isEqualTo(401);
        assertThat(statut(get("/api/auth/moi"), jetonPlateforme)).isEqualTo(401);
    }

    @Test
    void sansJetonToutEstRefuseSaufLaConnexion() throws Exception {
        assertThat(statut(get("/api/plateforme/entreprises"), null)).isEqualTo(401);
        assertThat(statut(get("/api/plateforme/journal"), null)).isEqualTo(401);
        assertThat(statut(get("/api/plateforme/statistiques"), null)).isEqualTo(401);
        assertThat(statut(get("/api/plateforme/auth/moi"), null)).isEqualTo(401);
        assertThat(statut(post("/api/plateforme/auth/deconnexion"), null)).isEqualTo(401);

        // un vieux jeton envoye par erreur ne bloque pas la connexion
        MvcResult connexion = mockMvc.perform(post("/api/plateforme/auth/connexion")
                .with(ip())
                .header("Authorization", "Bearer jeton.perime.invalide")
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpsConnexion(EMAIL_PROPRIETAIRE, MOT_DE_PASSE_PROPRIETAIRE))).andReturn();
        assertThat(connexion.getResponse().getStatus()).isEqualTo(200);

        MvcResult inconnu = connecterPlateforme("inconnu-" + suffixe + "@ci.test", "PhraseDePasseInconnue-0");
        assertThat(inconnu.getResponse().getStatus()).isEqualTo(401);
        assertThat(inconnu.getResponse().getContentAsString()).contains("IDENTIFIANTS_INVALIDES");
    }

    @Test
    void laDeconnexionInvalideLeJeton() throws Exception {
        String jeton = connecterPlateforme();
        assertThat(statut(get("/api/plateforme/auth/moi"), jeton)).isEqualTo(200);

        assertThat(statut(post("/api/plateforme/auth/deconnexion"), jeton)).isEqualTo(200);
        assertThat(statut(get("/api/plateforme/auth/moi"), jeton)).isEqualTo(401);

        // la deconnexion ferme toutes les sessions du compte : nouveau jeton pour les autres tests
        jetonPlateforme = connecterPlateforme();
        assertThat(statut(get("/api/plateforme/auth/moi"), jetonPlateforme)).isEqualTo(200);
    }

    // ------------------------------------------------------------------ parcours complet

    @Test
    void creationSuspensionReactivationEtJournal() throws Exception {
        // --- DEMO1 : creation, entreprise prete a l'emploi
        JsonNode demo1 = creer(codeDemo1, "admin-demo1-" + suffixe.toLowerCase(Locale.ROOT) + "@ci.test");
        UUID idDemo1 = UUID.fromString(demo1.path("entreprise").path("id").asString());
        UUID adminDemo1 = UUID.fromString(demo1.path("admin").path("id").asString());
        assertThat(demo1.path("entreprise").path("code").asString()).isEqualTo(codeDemo1);
        assertThat(demo1.path("entreprise").path("statut").asString()).isEqualTo("ACTIVE");
        assertThat(demo1.path("borne").path("motDePasse").asString()).isNotBlank();

        JsonNode vue = donnees(executer(get("/api/plateforme/entreprises/" + idDemo1), jetonPlateforme));
        assertThat(vue.path("utilisateursActifs").path("ADMIN").asLong()).isEqualTo(1);
        assertThat(vue.path("utilisateursActifs").path("BORNE").asLong()).isEqualTo(1);
        assertThat(vue.path("utilisateursActifs").path("EMPLOYE").asLong()).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from horaire_jour where entreprise_id = ?",
                Long.class, idDemo1)).isEqualTo(7L);
        assertThat(jdbcTemplate.queryForObject("select count(*) from jour_ferie where entreprise_id = ?",
                Long.class, idDemo1)).isPositive();
        assertThat(jdbcTemplate.queryForObject("select count(*) from journal_audit where entreprise_id = ? "
                + "and action = 'ADMIN_INITIAL_CREE'", Long.class, idDemo1))
                .as("la création est tracée dans le journal de la nouvelle entreprise").isEqualTo(1L);

        MvcResult connexionAdmin1 = connecterEntreprise(demo1.path("admin").path("email").asString(),
                demo1.path("admin").path("motDePasseTemporaire").asString(), codeDemo1);
        assertThat(connexionAdmin1.getResponse().getStatus()).isEqualTo(200);
        JsonNode sessionAdmin1 = donnees(connexionAdmin1);
        assertThat(sessionAdmin1.path("doitChangerMotDePasse").asBoolean()).isTrue();
        String jetonAdmin1 = sessionAdmin1.path("accessToken").asString();

        // --- DEMO2 : son admin ne voit pas les donnees de DEMO1
        JsonNode demo2 = creer(codeDemo2, "admin-demo2-" + suffixe.toLowerCase(Locale.ROOT) + "@ci.test");
        UUID adminDemo2 = UUID.fromString(demo2.path("admin").path("id").asString());
        String motDePasseTemporaire2 = demo2.path("admin").path("motDePasseTemporaire").asString();
        MvcResult connexionAdmin2 = connecterEntreprise(demo2.path("admin").path("email").asString(),
                motDePasseTemporaire2, codeDemo2);
        String jetonTemporaire2 = donnees(connexionAdmin2).path("accessToken").asString();
        MvcResult changement = mockMvc.perform(post("/api/auth/mot-de-passe")
                .header("Authorization", "Bearer " + jetonTemporaire2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ancienMotDePasse\":\"" + motDePasseTemporaire2
                        + "\",\"nouveauMotDePasse\":\"NouveauSecret-42x\"}")).andReturn();
        assertThat(changement.getResponse().getStatus()).isEqualTo(200);
        String jetonAdmin2 = donnees(changement).path("accessToken").asString();

        assertThat(statut(get("/api/admin/utilisateurs/" + adminDemo2), jetonAdmin2)).as("témoin").isEqualTo(200);
        assertThat(statut(get("/api/admin/utilisateurs/" + adminDemo1), jetonAdmin2)).isEqualTo(404);

        // --- doublon : 409, aucune ligne orpheline
        Long avant = jdbcTemplate.queryForObject("select count(*) from entreprise", Long.class);
        MvcResult doublon = executer(post("/api/plateforme/entreprises")
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpsCreation(codeDemo1.toLowerCase(Locale.ROOT), "autre-" + suffixe + "@ci.test")),
                jetonPlateforme);
        assertThat(doublon.getResponse().getStatus()).isEqualTo(409);
        assertThat(doublon.getResponse().getContentAsString()).contains("CODE_ENTREPRISE_DEJA_UTILISE");
        assertThat(jdbcTemplate.queryForObject("select count(*) from entreprise", Long.class)).isEqualTo(avant);

        // --- suspension de DEMO1 : son admin est bloque, DEMO2 n'est pas affectee
        MvcResult suspension = executer(post("/api/plateforme/entreprises/" + idDemo1 + "/suspendre")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\"Test CI " + suffixe + "\"}"), jetonPlateforme);
        assertThat(suspension.getResponse().getStatus()).isEqualTo(200);
        assertThat(donnees(suspension).path("statut").asString()).isEqualTo("SUSPENDUE");

        MvcResult bloque = executer(get("/api/auth/moi"), jetonAdmin1);
        assertThat(bloque.getResponse().getStatus()).isEqualTo(403);
        assertThat(bloque.getResponse().getContentAsString()).contains("ENTREPRISE_SUSPENDUE");
        assertThat(statut(get("/api/auth/moi"), jetonAdmin2)).isEqualTo(200);

        // idempotent
        assertThat(statut(post("/api/plateforme/entreprises/" + idDemo1 + "/suspendre")
                .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"encore\"}"), jetonPlateforme))
                .isEqualTo(200);

        // --- reactivation
        MvcResult reactivation = executer(post("/api/plateforme/entreprises/" + idDemo1 + "/reactiver"), jetonPlateforme);
        assertThat(reactivation.getResponse().getStatus()).isEqualTo(200);
        assertThat(donnees(reactivation).path("statut").asString()).isEqualTo("ACTIVE");
        assertThat(statut(get("/api/auth/moi"), jetonAdmin1)).isEqualTo(200);

        // --- la liste ne contient que des compteurs : ni email, ni nom, ni prenom d'un compte
        String liste = executer(get("/api/plateforme/entreprises"), jetonPlateforme).getResponse().getContentAsString();
        assertThat(liste).contains(codeDemo1).contains(codeDemo2)
                .doesNotContain("@ci.test")
                .doesNotContain("\"email\"")
                .doesNotContain("\"prenom\"")
                .doesNotContain("NomAdmin" + suffixe)
                .doesNotContain("PrenomAdmin" + suffixe);

        // --- journal de la plateforme
        JsonNode journal = donnees(executer(get("/api/plateforme/journal?page=0&taille=100"), jetonPlateforme));
        List<String> lignes = new ArrayList<>();
        for (JsonNode ligne : journal.path("contenu")) {
            lignes.add(ligne.path("action").asString() + "|" + ligne.path("entrepriseCode").asString());
        }
        assertThat(lignes).contains("ENTREPRISE_CREEE|" + codeDemo1, "ENTREPRISE_CREEE|" + codeDemo2,
                "ENTREPRISE_SUSPENDUE|" + codeDemo1, "ENTREPRISE_REACTIVEE|" + codeDemo1);
        assertThat(lignes.stream().filter(l -> l.equals("ENTREPRISE_SUSPENDUE|" + codeDemo1)).count())
                .as("la seconde suspension (idempotente) n'est pas journalisée").isEqualTo(1);
        String journalBrut = journal.toString();
        assertThat(journalBrut).doesNotContain(motDePasseTemporaire2)
                .doesNotContain(demo1.path("admin").path("motDePasseTemporaire").asString())
                .doesNotContain(demo1.path("borne").path("motDePasse").asString());
    }

    // ------------------------------------------------------------------ statistiques

    @Test
    void lesStatistiquesDUneEntrepriseNeComptentQueSesPropresPointages() throws Exception {
        JsonNode stats1 = creer("DEMO3-" + suffixe, "admin-demo3-" + suffixe.toLowerCase(Locale.ROOT) + "@ci.test");
        JsonNode stats2 = creer("DEMO4-" + suffixe, "admin-demo4-" + suffixe.toLowerCase(Locale.ROOT) + "@ci.test");
        UUID idStats1 = UUID.fromString(stats1.path("entreprise").path("id").asString());
        UUID idStats2 = UUID.fromString(stats2.path("entreprise").path("id").asString());
        UUID adminStats2 = UUID.fromString(stats2.path("admin").path("id").asString());

        // un pointage du jour pour l'entreprise 2 uniquement (insertion directe : pas besoin de QR ici)
        LocalDate aujourdhui = LocalDate.now(ZoneId.of("Africa/Douala"));
        jdbcTemplate.update("insert into pointage (id, entreprise_id, utilisateur_id, date_locale, horodatage, "
                        + "heure_locale, type, statut, minutes, qr_jti, request_id) values (?,?,?,?,?,?,?,?,?,?,?)",
                UUID.randomUUID(), idStats2, adminStats2, aujourdhui, Timestamp.from(Instant.now()),
                LocalTime.of(8, 30), "ENTREE", "A_L_HEURE", 0, UUID.randomUUID().toString(), UUID.randomUUID());

        JsonNode vue1 = donnees(executer(get("/api/plateforme/entreprises/" + idStats1 + "/statistiques?jours=7"),
                jetonPlateforme));
        JsonNode vue2 = donnees(executer(get("/api/plateforme/entreprises/" + idStats2 + "/statistiques?jours=7"),
                jetonPlateforme));
        assertThat(vue1.path("jours").size()).isEqualTo(7);
        assertThat(vue2.path("fin").asString()).isEqualTo(aujourdhui.toString());
        long total1 = 0;
        for (JsonNode jour : vue1.path("jours")) {
            total1 += jour.path("pointages").asLong();
        }
        assertThat(total1).as("les pointages de l'autre entreprise ne sont pas comptés").isZero();
        assertThat(vue2.path("jours").get(6).path("pointages").asLong()).isEqualTo(1);
        assertThat(vue2.path("jours").get(6).path("presents").asLong())
                .as("seuls les employés sont comptés présents").isZero();

        String brut = executer(get("/api/plateforme/entreprises/" + idStats2 + "/statistiques"), jetonPlateforme)
                .getResponse().getContentAsString();
        assertThat(brut).doesNotContain("@ci.test").doesNotContain(adminStats2.toString());

        JsonNode globale = donnees(executer(get("/api/plateforme/statistiques?jours=30"), jetonPlateforme));
        assertThat(globale.path("jours").size()).isEqualTo(30);
        assertThat(globale.path("jours").get(29).path("pointages").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(globale.path("entreprisesActives").asLong()).isGreaterThanOrEqualTo(2);

        assertThat(statut(get("/api/plateforme/entreprises/" + idStats1 + "/statistiques?jours=6"), jetonPlateforme))
                .isEqualTo(400);
        assertThat(statut(get("/api/plateforme/statistiques?jours=91"), jetonPlateforme)).isEqualTo(400);
        MvcResult inconnue = executer(get("/api/plateforme/entreprises/" + UUID.randomUUID() + "/statistiques"),
                jetonPlateforme);
        assertThat(inconnue.getResponse().getStatus()).isEqualTo(404);
        assertThat(inconnue.getResponse().getContentAsString()).contains("ENTREPRISE_INTROUVABLE");
    }

    @Test
    void creationRefuseeAvecUnFuseauInconnuSansLigneOrpheline() throws Exception {
        Long avant = jdbcTemplate.queryForObject("select count(*) from entreprise", Long.class);
        String corps = corpsCreation("FUS-" + suffixe, "fus-" + suffixe.toLowerCase(Locale.ROOT) + "@ci.test")
                .replace("\"nom\":\"Démo", "\"fuseauHoraire\":\"Afrique/Nulle-Part\",\"nom\":\"Démo");
        MvcResult reponse = executer(post("/api/plateforme/entreprises")
                .contentType(MediaType.APPLICATION_JSON).content(corps), jetonPlateforme);
        assertThat(reponse.getResponse().getStatus()).isEqualTo(400);
        assertThat(reponse.getResponse().getContentAsString()).contains("FUSEAU_HORAIRE_INVALIDE");
        assertThat(jdbcTemplate.queryForObject("select count(*) from entreprise", Long.class)).isEqualTo(avant);
    }

    // ------------------------------------------------------------------ outils

    private JsonNode creer(String code, String emailAdmin) throws Exception {
        MvcResult reponse = executer(post("/api/plateforme/entreprises")
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpsCreation(code, emailAdmin)), jetonPlateforme);
        assertThat(reponse.getResponse().getStatus()).as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode donnees = donnees(reponse);
        entreprisesCreees.add(UUID.fromString(donnees.path("entreprise").path("id").asString()));
        return donnees;
    }

    private String corpsCreation(String code, String emailAdmin) {
        return "{\"code\":\"" + code + "\",\"nom\":\"Démo " + code + "\",\"admin\":{\"nom\":\"NomAdmin" + suffixe
                + "\",\"prenom\":\"PrenomAdmin" + suffixe + "\",\"email\":\"" + emailAdmin + "\"}}";
    }

    private String connecterPlateforme() throws Exception {
        MvcResult reponse = connecterPlateforme(EMAIL_PROPRIETAIRE, MOT_DE_PASSE_PROPRIETAIRE);
        assertThat(reponse.getResponse().getStatus()).as(reponse.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode donnees = donnees(reponse);
        assertThat(donnees.path("expireDans").asLong()).isEqualTo(3600);
        return donnees.path("jetonAcces").asString();
    }

    private MvcResult connecterPlateforme(String email, String motDePasse) throws Exception {
        return mockMvc.perform(post("/api/plateforme/auth/connexion")
                .with(ip())
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpsConnexion(email, motDePasse))).andReturn();
    }

    private MvcResult connecterEntreprise(String email, String motDePasse, String code) throws Exception {
        return mockMvc.perform(post("/api/auth/connexion")
                .with(ip())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifiant\":\"" + email + "\",\"motDePasse\":\"" + motDePasse
                        + "\",\"codeEntreprise\":\"" + code + "\"}")).andReturn();
    }

    private static String corpsConnexion(String email, String motDePasse) {
        return "{\"email\":\"" + email + "\",\"motDePasse\":\"" + motDePasse + "\"}";
    }

    /** Adresse distincte a chaque connexion : le limiteur (partage avec les autres classes de test) n'interfere pas. */
    private RequestPostProcessor ip() {
        String adresse = "198.51.100." + (++compteurIp % 250 + 1);
        return requete -> {
            requete.setRemoteAddr(adresse);
            return requete;
        };
    }

    private MvcResult executer(MockHttpServletRequestBuilder requete, String jeton) throws Exception {
        if (jeton != null) {
            requete.header("Authorization", "Bearer " + jeton);
        }
        return mockMvc.perform(requete).andReturn();
    }

    private int statut(MockHttpServletRequestBuilder requete, String jeton) throws Exception {
        return executer(requete, jeton).getResponse().getStatus();
    }

    private JsonNode donnees(MvcResult resultat) throws Exception {
        return jsonMapper.readTree(resultat.getResponse().getContentAsString()).path("donnees");
    }
}
