package com.example.presencencl_backend.isolation;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.config.InitialisationParametres;
import com.example.presencencl_backend.config.LimitationConnexionProperties;
import com.example.presencencl_backend.config.SecuriteProperties;
import com.example.presencencl_backend.dto.employe.JournalAuditResponse;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.OrigineJourFerie;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.JourFerieRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.repository.UtilisateurSpecifications;
import com.example.presencencl_backend.service.AuditService;
import com.example.presencencl_backend.service.BorneService;
import com.example.presencencl_backend.service.EmployeService;
import com.example.presencencl_backend.service.JwtService;
import com.example.presencencl_backend.service.MotDePasseService;
import com.example.presencencl_backend.service.ParametresService;
import com.example.presencencl_backend.service.RapportPresenceService;
import com.example.presencencl_backend.service.TableauBordService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Cloisonnement entre deux entreprises « jumelles » A et B (memes email, matricule et jour ferie).
 * Base PostgreSQL jetable de la CI uniquement (jamais Supabase) : desactive hors CI.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@EnabledIfEnvironmentVariable(named = "CI", matches = "true",
        disabledReason = "Nécessite la base PostgreSQL de test de la CI GitHub")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IsolationEntreprisesTests {

    private static final String MOT_DE_PASSE = "MotDePasseIsolation-1";
    private static final LocalDate FERIE_COMMUN = LocalDate.of(2031, 3, 3);

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntrepriseRepository entrepriseRepository;
    @Autowired private UtilisateurRepository utilisateurRepository;
    @Autowired private HoraireJourRepository horaireJourRepository;
    @Autowired private JourFerieRepository jourFerieRepository;
    @Autowired private ParametresService parametresService;
    @Autowired private TableauBordService tableauBordService;
    @Autowired private RapportPresenceService rapportPresenceService;
    @Autowired private MotDePasseService motDePasseService;
    @Autowired private JwtService jwtService;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private JwtDecoder jwtDecoder;
    @Autowired private SecuriteProperties securiteProperties;
    @Autowired private BorneService borneService;
    @Autowired private AuditService auditService;
    @Autowired private EmployeService employeService;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private LimitationConnexionProperties limitationProperties;
    @Autowired private MockMvc mockMvc;

    private final String suffixe = UUID.randomUUID().toString().substring(0, 8).toLowerCase(Locale.ROOT);
    private final String emailJumeau = "jumeau-" + suffixe + "@iso.test";
    private final String matriculeJumeau = ("ISO-" + suffixe).toUpperCase(Locale.ROOT);
    private final String emailAdminA = "admin-a-" + suffixe + "@iso.test";

    private UUID entrepriseA;
    private UUID entrepriseB;
    private final String codeA = ("ISOA" + suffixe).toUpperCase(Locale.ROOT);
    private final String codeB = ("ISOB" + suffixe).toUpperCase(Locale.ROOT);
    private UUID employeA;
    private UUID employeB;
    private Utilisateur adminA;
    private UUID ferieA;
    private UUID ferieB;
    private final List<UUID> entreprisesCreees = new ArrayList<>();
    private final List<UUID> utilisateursNclCrees = new ArrayList<>();

    @BeforeAll
    void preparer() {
        assertThat(jdbcTemplate.queryForObject("select current_database()", String.class))
                .as("ce test ne doit tourner que sur la base jetable de la CI")
                .isEqualTo("presencencl_test");

        entrepriseA = creerEntreprise(codeA, "Entreprise A " + suffixe);
        entrepriseB = creerEntreprise(codeB, "Entreprise B " + suffixe);

        employeA = pour(entrepriseA, () -> creerUtilisateur(emailJumeau, matriculeJumeau, Role.EMPLOYE).getId());
        employeB = pour(entrepriseB, () -> creerUtilisateur(emailJumeau, matriculeJumeau, Role.EMPLOYE).getId());
        adminA = pour(entrepriseA, () -> creerUtilisateur(emailAdminA, null, Role.ADMIN));
        ferieA = pour(entrepriseA, this::creerFerie);
        ferieB = pour(entrepriseB, this::creerFerie);
    }

    @AfterEach
    void contexteToujoursRendu() {
        assertThat(ContexteEntreprise.courante()).isEqualTo(ContexteEntreprise.FERME);
    }

    /**
     * Les classes de test partagent la meme base : les entreprises creees ici (A, B, C) et toutes leurs donnees
     * sont supprimees a la fin, meme en cas d'echec, pour laisser la base comme au depart.
     */
    @AfterAll
    void supprimerLesEntreprisesDeTest() {
        // comptes de test crees dans l'entreprise historique (NCL), qui elle est conservee
        for (UUID utilisateur : utilisateursNclCrees) {
            jdbcTemplate.update("delete from refresh_token where utilisateur_id = ?", utilisateur);
            jdbcTemplate.update("delete from journal_audit where cible_id = ? or acteur_id = ?", utilisateur, utilisateur);
            jdbcTemplate.update("delete from utilisateur where id = ?", utilisateur);
        }
        for (UUID entreprise : entreprisesCreees) {
            jdbcTemplate.update("delete from refresh_token where utilisateur_id in "
                    + "(select id from utilisateur where entreprise_id = ?)", entreprise);
            jdbcTemplate.update("delete from journal_audit where entreprise_id = ?", entreprise);
            for (String table : List.of("correction_pointage", "pointage", "convocation", "periode_absence",
                    "horaire_jour", "jour_ferie", "utilisateur")) {
                jdbcTemplate.update("delete from " + table + " where entreprise_id = ?", entreprise);
            }
            jdbcTemplate.update("delete from entreprise where id = ?", entreprise);
        }
        Long restantes = jdbcTemplate.queryForObject("select count(*) from entreprise", Long.class);
        assertThat(restantes).as("seule l'entreprise historique doit rester").isEqualTo(1L);
    }

    // ------------------------------------------------------------------ identifiants reserves (contrainte CHECK)

    /**
     * Copie de la ligne valide de l'entreprise historique : toutes les colonnes NOT NULL sont renseignees, seuls l'id
     * et le code (unique) changent. Seule la contrainte CHECK sur l'id peut donc faire echouer l'insertion.
     */
    private static final String COPIE_DE_NCL = "insert into entreprise (id, code, nom, fuseau_horaire, "
            + "tolerance_retard_minutes, statut, cree_le, modifie_le, version) "
            + "select ?, ?, nom, fuseau_horaire, tolerance_retard_minutes, statut, cree_le, modifie_le, version "
            + "from entreprise where code = 'NCL'";

    @Test
    void laContrainteDesIdentifiantsReservesExiste() {
        Long contrainte = jdbcTemplate.queryForObject(
                "select count(*) from pg_constraint where conname = 'ck_entreprise_id_non_reserve'", Long.class);
        assertThat(contrainte).isEqualTo(1L);
    }

    @Test
    void uneCopieAvecUnIdentifiantNormalEstAcceptee() {
        UUID normal = UUID.randomUUID();
        try {
            int inserees = jdbcTemplate.update(COPIE_DE_NCL, normal, codeDeTest("N"));
            assertThat(inserees).as("témoin : la copie de NCL est une ligne valide").isEqualTo(1);
        } finally {
            jdbcTemplate.update("delete from entreprise where id = ?", normal);
        }
    }

    @Test
    void lIdentifiantFermeEstInterditEnBase() {
        verifierIdentifiantRefuse(ContexteEntreprise.FERME, codeDeTest("F"));
    }

    @Test
    void lIdentifiantRacineEstInterditEnBase() {
        verifierIdentifiantRefuse(ContexteEntreprise.RACINE, codeDeTest("R"));
    }

    private void verifierIdentifiantRefuse(UUID reserve, String code) {
        try {
            assertThatThrownBy(() -> jdbcTemplate.update(COPIE_DE_NCL, reserve, code))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_entreprise_id_non_reserve");
        } finally {
            jdbcTemplate.update("delete from entreprise where id = ?", reserve);
        }
        Long restantes = jdbcTemplate.queryForObject("select count(*) from entreprise where id = ?", Long.class, reserve);
        assertThat(restantes).isZero();
    }

    /** Code unique (30 caracteres max) : RES + suffixe aleatoire + lettre du cas. */
    private String codeDeTest(String cas) {
        return ("RES" + suffixe + cas).toUpperCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ repositories

    @Test
    void lInsertionRecoitLEntrepriseDuContexte() {
        assertThat(jdbcTemplate.queryForObject("select entreprise_id from utilisateur where id = ?", UUID.class, employeA))
                .isEqualTo(entrepriseA);
        assertThat(jdbcTemplate.queryForObject("select entreprise_id from utilisateur where id = ?", UUID.class, employeB))
                .isEqualTo(entrepriseB);
        assertThat(adminA.getEntrepriseId()).isEqualTo(entrepriseA);
    }

    @Test
    void findAllEtCountSontLimitesALEntreprise() {
        List<Utilisateur> vusParA = pour(entrepriseA, utilisateurRepository::findAll);
        assertThat(vusParA).extracting(Utilisateur::getEntrepriseId).containsOnly(entrepriseA);
        assertThat(vusParA).extracting(Utilisateur::getId).contains(employeA, adminA.getId()).doesNotContain(employeB);

        long utilisateursA = pour(entrepriseA, utilisateurRepository::count);
        long utilisateursB = pour(entrepriseB, utilisateurRepository::count);
        long horairesA = pour(entrepriseA, horaireJourRepository::count);
        assertThat(utilisateursA).isEqualTo(2);
        assertThat(utilisateursB).isEqualTo(1);
        assertThat(horairesA).isEqualTo(7);
    }

    @Test
    void findByIdDUneLigneDeLAutreEntrepriseEstVide() {
        assertThat(pour(entrepriseA, () -> utilisateurRepository.findById(employeB))).isEmpty();
        assertThat(pour(entrepriseA, () -> jourFerieRepository.findById(ferieB))).isEmpty();
        assertThat(pour(entrepriseA, () -> utilisateurRepository.findAllById(List.of(employeA, employeB))))
                .extracting(Utilisateur::getId).containsExactly(employeA);
        assertThat(pour(entrepriseB, () -> utilisateurRepository.findById(employeB))).isPresent();
        // seul le mode racine (explicite) voit les deux
        assertThat(ContexteEntreprise.enModeRacine(() -> utilisateurRepository.findAllById(List.of(employeA, employeB))))
                .hasSize(2);
    }

    @Test
    void methodesDeriveesRequetesEtSpecificationsSontLimitees() {
        // sans filtre, findByEmailIgnoreCase trouverait 2 lignes et echouerait
        assertThat(pour(entrepriseA, () -> utilisateurRepository.findByEmailIgnoreCase(emailJumeau)))
                .map(Utilisateur::getId).contains(employeA);
        assertThat(pour(entrepriseB, () -> utilisateurRepository.findByMatriculeIgnoreCase(matriculeJumeau)))
                .map(Utilisateur::getId).contains(employeB);
        assertThat(pour(entrepriseA, () -> utilisateurRepository.findByRoleOrderByNomAscPrenomAsc(Role.EMPLOYE)))
                .extracting(Utilisateur::getId).containsExactly(employeA);
        assertThat(pour(entrepriseA, () -> utilisateurRepository.findAll(
                UtilisateurSpecifications.rechercher(suffixe, null, null, null))))
                .extracting(Utilisateur::getEntrepriseId).containsOnly(entrepriseA);
        assertThat(pour(entrepriseA, () -> jourFerieRepository.findByDate(FERIE_COMMUN)))
                .map(JourFerie::getId).contains(ferieA);
        // requete JPQL explicite (avec verrou) : meme protection
        Optional<Utilisateur> verrouille = pour(entrepriseA,
                () -> transactionTemplate.execute(s -> utilisateurRepository.verrouillerParId(employeB)));
        assertThat(verrouille).isEmpty();
        assertThat(pour(entrepriseA, () -> utilisateurRepository.existsByEmailIgnoreCase(emailJumeau))).isTrue();
        assertThat(pour(entrepriseA, () -> horaireJourRepository.findByJour(JourSemaine.LUNDI)))
                .map(h -> h.getEntrepriseId()).contains(entrepriseA);
    }

    @Test
    void contexteFermeNeLitRienEtNEcritRien() {
        assertThat(utilisateurRepository.count()).isZero();
        assertThat(utilisateurRepository.findById(employeA)).isEmpty();
        assertThat(horaireJourRepository.findAll()).isEmpty();
        assertThatThrownBy(() -> transactionTemplate.execute(s -> {
            Utilisateur u = nouvelUtilisateur("ferme-" + suffixe + "@iso.test", null, Role.EMPLOYE);
            return utilisateurRepository.saveAndFlush(u);
        })).as("l'entreprise « fermée » n'existe pas : la clé étrangère refuse l'insertion")
                .isInstanceOf(RuntimeException.class);
    }

    // ------------------------------------------------------------------ services

    @Test
    void parametresTableauDeBordEtRapportsNeVoientQueLEntrepriseCourante() {
        assertThat(pour(entrepriseA, () -> parametresService.consulter().nomEntreprise()))
                .isEqualTo("Entreprise A " + suffixe);
        assertThat(pour(entrepriseB, () -> parametresService.consulter().nomEntreprise()))
                .isEqualTo("Entreprise B " + suffixe);

        assertThat(pour(entrepriseA, () -> tableauBordService.consulter(null).employesActifs())).isEqualTo(1);

        LocalDate aujourdhui = pour(entrepriseA, () -> parametresService.maintenant().toLocalDate());
        var rapport = pour(entrepriseA, () -> rapportPresenceService.preparer(aujourdhui.minusDays(7), aujourdhui, null, null));
        assertThat(rapport.entreprise()).isEqualTo("Entreprise A " + suffixe);
        assertThat(rapport.lignes()).extracting(PresenceJourResponse::utilisateurId).doesNotContain(employeB);
    }

    // ------------------------------------------------------------------ HTTP

    @Test
    void unAdminDeANAccedePasAUnEmployeDeB() throws Exception {
        String jeton = "Bearer " + jwtService.generer(adminA, null);

        MvcResult autreEntreprise = mockMvc.perform(get("/api/admin/utilisateurs/{id}", employeB)
                .header("Authorization", jeton)).andReturn();
        assertThat(autreEntreprise.getResponse().getStatus()).isEqualTo(404);

        MvcResult memeEntreprise = mockMvc.perform(get("/api/admin/utilisateurs/{id}", employeA)
                .header("Authorization", jeton)).andReturn();
        assertThat(memeEntreprise.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void sansCodeSeulLeCompteDeLEntrepriseHistoriqueEstVise() throws Exception {
        // le meme email existe dans NCL, A et B : sans code, seul le compte de NCL peut etre ouvert
        UUID ncl = jdbcTemplate.queryForObject("select id from entreprise where code = 'NCL'", UUID.class);
        UUID employeNcl = pour(ncl, () -> creerUtilisateur(emailJumeau, null, Role.EMPLOYE).getId());
        utilisateursNclCrees.add(employeNcl);

        MvcResult sansCode = connecter(ipDeTest(), emailJumeau, MOT_DE_PASSE, null, appareilDeTest());
        assertThat(sansCode.getResponse().getStatus()).isEqualTo(200);
        JsonNode donnees = jsonMapper.readTree(sansCode.getResponse().getContentAsString()).path("donnees");
        assertThat(donnees.path("utilisateur").path("id").asString()).isEqualTo(employeNcl.toString());
        assertThat(donnees.path("entreprise").path("code").asString()).isEqualTo("NCL");

        // un compte de A (identifiant absent de NCL) ne s'ouvre jamais sans son code
        MvcResult adminASansCode = connecter(ipDeTest(), emailAdminA, MOT_DE_PASSE, null, null);
        assertThat(adminASansCode.getResponse().getStatus()).isEqualTo(401);
        assertThat(adminASansCode.getResponse().getContentAsString()).contains("IDENTIFIANTS_INVALIDES");

        // employe de A par son matricule (absent de NCL) : sans code, refuse comme un identifiant inconnu
        MvcResult employeASansCode = connecter(ipDeTest(), matriculeJumeau, MOT_DE_PASSE, null, appareilDeTest());
        assertThat(employeASansCode.getResponse().getStatus()).isEqualTo(401);
        assertThat(employeASansCode.getResponse().getContentAsString()).contains("IDENTIFIANTS_INVALIDES");

        MvcResult adminAAvecCode = connecter(ipDeTest(), emailAdminA, MOT_DE_PASSE, codeA, null);
        assertThat(adminAAvecCode.getResponse().getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ module 2 : entreprise dans le jeton

    @Test
    void leJetonEmisContientLEntrepriseDeLUtilisateur() {
        Jwt jwt = jwtDecoder.decode(jwtService.generer(adminA, null));
        assertThat(jwt.getClaimAsString(JwtService.CLAIM_ENTREPRISE)).isEqualTo(entrepriseA.toString());
    }

    @Test
    void unJetonQuiAnnonceAPourUnUtilisateurDeBEstRefuse() throws Exception {
        MvcResult forge = mockMvc.perform(get("/api/auth/moi")
                .header("Authorization", "Bearer " + jetonForge(employeB, entrepriseA))).andReturn();
        assertThat(forge.getResponse().getStatus()).isEqualTo(401);
        assertThat(forge.getResponse().getContentAsString()).contains("JETON_INVALIDE");

        // temoin : le meme jeton avec la bonne entreprise est accepte
        MvcResult temoin = mockMvc.perform(get("/api/auth/moi")
                .header("Authorization", "Bearer " + jetonForge(employeB, entrepriseB))).andReturn();
        assertThat(temoin.getResponse().getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ module 2 : QR lie a l'entreprise

    @Test
    void unQrDeLEntrepriseANePeutPasServirAUnEmployeDeB() throws Exception {
        String jetonEmployeB = "Bearer " + jwtService.generer(
                pour(entrepriseB, () -> utilisateurRepository.findById(employeB)).orElseThrow(), null);

        String qrDeA = pour(entrepriseA, () -> borneService.generer(UUID.randomUUID())).token();
        MvcResult refuse = pointer(jetonEmployeB, qrDeA);
        assertThat(refuse.getResponse().getStatus()).isEqualTo(400);
        assertThat(refuse.getResponse().getContentAsString()).contains("QR_INVALIDE");
        // le refus est journalise dans l'entreprise de l'employe (transaction séparée, le pointage est annulé)
        Long refus = jdbcTemplate.queryForObject("select count(*) from journal_audit where action = 'POINTAGE_REFUSE' "
                + "and cible_id = ? and entreprise_id = ?", Long.class, employeB, entrepriseB);
        assertThat(refus).isPositive();

        // temoin : un QR de B est accepte comme QR (le resultat depend du jour et de l'heure, jamais QR_INVALIDE)
        String qrDeB = pour(entrepriseB, () -> borneService.generer(UUID.randomUUID())).token();
        MvcResult temoin = pointer(jetonEmployeB, qrDeB);
        assertThat(temoin.getResponse().getContentAsString()).doesNotContain("QR_INVALIDE");
        assertThat(temoin.getResponse().getStatus()).isLessThan(500);
    }

    // ------------------------------------------------------------------ module 2 : entreprise suspendue

    @Test
    void uneEntrepriseSuspendueNePeutNiSeConnecterNiRafraichirNiAppelerLAPI() throws Exception {
        String codeC = ("ISOC" + suffixe).toUpperCase(Locale.ROOT);
        UUID entrepriseC = creerEntreprise(codeC, "Entreprise C " + suffixe);
        String emailC = "employe-c-" + suffixe + "@iso.test";
        String appareilC = appareilDeTest();
        String ip = ipDeTest();
        pour(entrepriseC, () -> creerUtilisateur(emailC, null, Role.EMPLOYE));

        // session ouverte pendant que C est active
        MvcResult connexion = connecter(ip, emailC, MOT_DE_PASSE, codeC, appareilC);
        assertThat(connexion.getResponse().getStatus()).isEqualTo(200);
        JsonNode donnees = jsonMapper.readTree(connexion.getResponse().getContentAsString()).path("donnees");
        String accessToken = donnees.path("accessToken").asString();
        String refreshToken = donnees.path("refreshToken").asString();

        jdbcTemplate.update("update entreprise set statut = 'SUSPENDUE' where id = ?", entrepriseC);

        MvcResult bonMotDePasse = connecter(ip, emailC, MOT_DE_PASSE, codeC, appareilC);
        assertThat(bonMotDePasse.getResponse().getStatus()).isEqualTo(403);
        assertThat(bonMotDePasse.getResponse().getContentAsString()).contains("ENTREPRISE_SUSPENDUE");

        // sans identifiants valides, le statut de l'entreprise n'est pas revele
        MvcResult mauvaisMotDePasse = connecter(ip, emailC, "MauvaisMotDePasse-9", codeC, appareilC);
        assertThat(mauvaisMotDePasse.getResponse().getStatus()).isEqualTo(401);
        assertThat(mauvaisMotDePasse.getResponse().getContentAsString())
                .contains("IDENTIFIANTS_INVALIDES").doesNotContain("ENTREPRISE_SUSPENDUE");

        MvcResult rafraichissement = rafraichir(refreshToken, appareilC);
        assertThat(rafraichissement.getResponse().getStatus()).isEqualTo(403);
        assertThat(rafraichissement.getResponse().getContentAsString()).contains("ENTREPRISE_SUSPENDUE");

        MvcResult route = mockMvc.perform(get("/api/auth/moi").header("Authorization", "Bearer " + accessToken))
                .andReturn();
        assertThat(route.getResponse().getStatus()).isEqualTo(403);
        assertThat(route.getResponse().getContentAsString()).contains("ENTREPRISE_SUSPENDUE");

        // la suspension ne revoque pas la session : a la reactivation, le meme refresh token fonctionne
        Long revoques = jdbcTemplate.queryForObject("select count(*) from refresh_token where revoque_le is not null "
                + "and utilisateur_id in (select id from utilisateur where entreprise_id = ?)", Long.class, entrepriseC);
        assertThat(revoques).isZero();
        jdbcTemplate.update("update entreprise set statut = 'ACTIVE' where id = ?", entrepriseC);
        assertThat(rafraichir(refreshToken, appareilC).getResponse().getStatus()).isEqualTo(200);

        Long auditSansEntreprise = jdbcTemplate.queryForObject("select count(*) from journal_audit where cible_id in "
                + "(select id from utilisateur where entreprise_id = ?) and (entreprise_id is null or entreprise_id <> ?)",
                Long.class, entrepriseC, entrepriseC);
        assertThat(auditSansEntreprise).as("l'audit de l'authentification porte l'entreprise de l'utilisateur").isZero();
    }

    // ------------------------------------------------------------------ module 2 : journal d'audit par entreprise

    @Test
    void lHistoriqueDUnEmployeDeANeMontreAucuneLigneDeB() {
        String ligneA = "ligne-A-" + suffixe;
        String ligneB = "ligne-B-" + suffixe;
        pour(entrepriseA, () -> {
            auditService.enregistrer(ActionAudit.PROFIL_MODIFIE, null, employeA, ligneA);
            return null;
        });
        // meme cible, autre entreprise : ne doit jamais apparaitre dans l'historique de A
        pour(entrepriseB, () -> {
            auditService.enregistrer(ActionAudit.PROFIL_MODIFIE, null, employeA, ligneB);
            return null;
        });

        assertThat(jdbcTemplate.queryForObject("select entreprise_id from journal_audit where details = ?",
                UUID.class, ligneA)).isEqualTo(entrepriseA);
        assertThat(jdbcTemplate.queryForObject("select entreprise_id from journal_audit where details = ?",
                UUID.class, ligneB)).isEqualTo(entrepriseB);

        List<String> details = pour(entrepriseA, () -> employeService.historique(employeA, 0, 100)).contenu().stream()
                .map(JournalAuditResponse::details).toList();
        assertThat(details).contains(ligneA).doesNotContain(ligneB);
    }

    // ------------------------------------------------------------------ module 6 : journal de l'entreprise (admin)

    @Test
    void leJournalDeLAdminDeANeMontreNiLesLignesDeBNiLesLignesSansEntreprise() throws Exception {
        String ligneA = "journal-A-" + suffixe;
        String ligneB = "journal-B-" + suffixe;
        String ligneSansEntreprise = "journal-sans-entreprise-" + suffixe;
        pour(entrepriseA, () -> {
            auditService.enregistrer(ActionAudit.PROFIL_MODIFIE, adminA.getId(), employeA, ligneA);
            return null;
        });
        pour(entrepriseB, () -> {
            auditService.enregistrer(ActionAudit.PROFIL_MODIFIE, adminA.getId(), employeA, ligneB);
            return null;
        });
        auditService.enregistrer(ActionAudit.CONNEXION_ECHOUEE, null, null, ligneSansEntreprise); // contexte ferme
        try {
            assertThat(jdbcTemplate.queryForObject("select count(*) from journal_audit where details = ? "
                    + "and entreprise_id is null", Long.class, ligneSansEntreprise)).isEqualTo(1L);

            MvcResult resultat = mockMvc.perform(get("/api/admin/journal")
                    .header("Authorization", "Bearer " + jwtService.generer(adminA, null))
                    .param("taille", "100")).andReturn();

            assertThat(resultat.getResponse().getStatus()).isEqualTo(200);
            String corps = resultat.getResponse().getContentAsString();
            assertThat(corps).contains(ligneA, "\"categorie\":\"COMPTES\"")
                    .doesNotContain(ligneB, ligneSansEntreprise);
        } finally {
            jdbcTemplate.update("delete from journal_audit where details = ?", ligneSansEntreprise);
        }
    }

    private MvcResult pointer(String jeton, String qr) throws Exception {
        return mockMvc.perform(post("/api/pointages").header("Authorization", jeton)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"qrToken\":\"" + qr + "\",\"requestId\":\"" + UUID.randomUUID() + "\"}")).andReturn();
    }

    private MvcResult rafraichir(String refreshToken, String appareilId) throws Exception {
        return mockMvc.perform(post("/api/auth/rafraichir").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\",\"appareilId\":\"" + appareilId + "\"}"))
                .andReturn();
    }

    /** Jeton signe avec la vraie cle (bean JwtEncoder) mais dont le contenu est choisi par le test (null = sans ent). */
    private String jetonForge(UUID sujet, UUID entreprise) {
        Instant maintenant = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(securiteProperties.jwtEmetteur())
                .subject(sujet.toString())
                .issuedAt(maintenant.minusSeconds(3600)) // ancien : la transition de 2a-1 l'aurait accepte
                .expiresAt(maintenant.plusSeconds(300))
                .id(UUID.randomUUID().toString())
                .claim(JwtService.CLAIM_ROLE, Role.EMPLOYE.name())
                .claim(JwtService.CLAIM_VERSION, 0);
        if (entreprise != null) {
            claims.claim(JwtService.CLAIM_ENTREPRISE, entreprise.toString());
        }
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    // ------------------------------------------------------------------ module 2a-2 : code entreprise, limitation

    @Test
    void unJetonSansEntrepriseEstRefuse() throws Exception {
        MvcResult sansEnt = mockMvc.perform(get("/api/auth/moi")
                .header("Authorization", "Bearer " + jetonForge(employeB, null))).andReturn();
        assertThat(sansEnt.getResponse().getStatus()).isEqualTo(401);
        assertThat(sansEnt.getResponse().getContentAsString()).contains("JETON_INVALIDE");
    }

    @Test
    void leCodeEntrepriseDesigneLeBonCompteQuandLeMatriculeExisteDansAEtB() throws Exception {
        String ip = ipDeTest();
        MvcResult avecA = connecter(ip, matriculeJumeau, MOT_DE_PASSE, codeA.toLowerCase(Locale.ROOT), appareilDeTest());
        assertThat(avecA.getResponse().getStatus()).isEqualTo(200);
        JsonNode donneesA = jsonMapper.readTree(avecA.getResponse().getContentAsString()).path("donnees");
        assertThat(donneesA.path("utilisateur").path("id").asString()).isEqualTo(employeA.toString());
        assertThat(donneesA.path("entreprise").path("code").asString()).isEqualTo(codeA);
        assertThat(donneesA.path("entreprise").path("nom").asString()).isEqualTo("Entreprise A " + suffixe);
        assertThat(jwtDecoder.decode(donneesA.path("accessToken").asString())
                .getClaimAsString(JwtService.CLAIM_ENTREPRISE)).isEqualTo(entrepriseA.toString());

        MvcResult avecB = connecter(ip, matriculeJumeau, MOT_DE_PASSE, " " + codeB + " ", appareilDeTest());
        assertThat(avecB.getResponse().getStatus()).isEqualTo(200);
        assertThat(jsonMapper.readTree(avecB.getResponse().getContentAsString())
                .path("donnees").path("utilisateur").path("id").asString()).isEqualTo(employeB.toString());

        MvcResult sansCode = connecter(ip, matriculeJumeau, MOT_DE_PASSE, null, appareilDeTest());
        assertThat(sansCode.getResponse().getStatus()).isEqualTo(401);
        assertThat(sansCode.getResponse().getContentAsString()).contains("IDENTIFIANTS_INVALIDES");
    }

    @Test
    void unCodeInconnuRepondExactementCommeUnMauvaisMotDePasse() throws Exception {
        String ip = ipDeTest();
        MvcResult codeInconnu = connecter(ip, emailAdminA, MOT_DE_PASSE, "INCONNU" + suffixe, null);
        MvcResult mauvaisMotDePasse = connecter(ip, emailAdminA, "MauvaisMotDePasse-9", codeA, null);

        assertThat(codeInconnu.getResponse().getStatus()).isEqualTo(401);
        assertThat(mauvaisMotDePasse.getResponse().getStatus()).isEqualTo(401);
        assertThat(corpsSansHorodatage(codeInconnu)).isEqualTo(corpsSansHorodatage(mauvaisMotDePasse));
    }

    @Test
    void repond429ApresTropDEchecsSurUnIdentifiant() throws Exception {
        // IP et identifiant propres a ce test : le limiteur est un singleton partage par toute la classe
        String ip = ipDeTest();
        String identifiant = "inconnu-" + UUID.randomUUID() + "@iso.test";
        int seuil = limitationProperties.maxEchecsParIdentifiant();
        for (int i = 0; i < seuil; i++) {
            assertThat(connecter(ip, identifiant, MOT_DE_PASSE, null, null).getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult bloque = connecter(ip, identifiant, MOT_DE_PASSE, null, null);
        assertThat(bloque.getResponse().getStatus()).isEqualTo(429);
        assertThat(bloque.getResponse().getContentAsString()).contains("TROP_DE_TENTATIVES");
        // meme identifiant depuis une autre IP : toujours bloque ; autre identifiant depuis cette IP : passe
        assertThat(connecter(ipDeTest(), identifiant, MOT_DE_PASSE, null, null).getResponse().getStatus()).isEqualTo(429);
        assertThat(connecter(ip, "autre-" + identifiant, MOT_DE_PASSE, null, null).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void repond429ApresTropDEchecsDepuisUneAdresseIp() throws Exception {
        String ip = ipDeTest();
        int seuil = limitationProperties.maxEchecsParIp();
        for (int i = 0; i < seuil; i++) {
            String identifiant = "inconnu-" + i + "-" + UUID.randomUUID() + "@iso.test";
            assertThat(connecter(ip, identifiant, MOT_DE_PASSE, null, null).getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult bloque = connecter(ip, "nouveau-" + UUID.randomUUID() + "@iso.test", MOT_DE_PASSE, null, null);
        assertThat(bloque.getResponse().getStatus()).isEqualTo(429);
        // une autre adresse n'est pas concernee
        assertThat(connecter(ipDeTest(), "nouveau-" + UUID.randomUUID() + "@iso.test", MOT_DE_PASSE, null, null)
                .getResponse().getStatus()).isEqualTo(401);
    }

    private MvcResult connecter(String ip, String identifiant, String motDePasse, String code, String appareilId)
            throws Exception {
        StringBuilder corps = new StringBuilder("{\"identifiant\":\"").append(identifiant)
                .append("\",\"motDePasse\":\"").append(motDePasse).append('"');
        if (code != null) {
            corps.append(",\"codeEntreprise\":\"").append(code).append('"');
        }
        if (appareilId != null) {
            corps.append(",\"appareilId\":\"").append(appareilId).append('"');
        }
        corps.append('}');
        return mockMvc.perform(post("/api/auth/connexion")
                .with(requete -> {
                    requete.setRemoteAddr(ip);
                    return requete;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(corps.toString())).andReturn();
    }

    /** Adresse distante factice et unique (le limiteur ne fait que la comparer) : jamais partagee avec un autre test. */
    private static String ipDeTest() {
        java.util.concurrent.ThreadLocalRandom aleatoire = java.util.concurrent.ThreadLocalRandom.current();
        return "198.51." + aleatoire.nextInt(0, 256) + "." + aleatoire.nextInt(1, 255) + "-" + UUID.randomUUID();
    }

    /** appareilId unique sur toute la base (contrainte ux_utilisateur_appareil). */
    private static String appareilDeTest() {
        return "iso-appareil-" + UUID.randomUUID();
    }

    private String corpsSansHorodatage(MvcResult resultat) throws Exception {
        JsonNode corps = jsonMapper.readTree(resultat.getResponse().getContentAsString());
        ((tools.jackson.databind.node.ObjectNode) corps).remove("horodatage");
        return corps.toString();
    }

    // ------------------------------------------------------------------ jeu de donnees

    private <T> T pour(UUID entreprise, Supplier<T> action) {
        return ContexteEntreprise.executerPour(entreprise, action);
    }

    private UUID creerEntreprise(String code, String nom) {
        UUID id = ContexteEntreprise.enModeRacine(() -> transactionTemplate.execute(s -> {
            Entreprise e = new Entreprise();
            e.setCode(code.toUpperCase(Locale.ROOT));
            e.setNom(nom);
            e.setFuseauHoraire("Africa/Douala");
            e.setToleranceRetardMinutes(0);
            e.setStatut(StatutEntreprise.ACTIVE);
            return entrepriseRepository.save(e).getId();
        }));
        entreprisesCreees.add(id);
        pour(id, () -> transactionTemplate.execute(s -> {
            for (JourSemaine jour : JourSemaine.values()) {
                horaireJourRepository.save(InitialisationParametres.horaireParDefaut(jour));
            }
            return null;
        }));
        return id;
    }

    private Utilisateur creerUtilisateur(String email, String matricule, Role role) {
        return transactionTemplate.execute(s -> utilisateurRepository.save(nouvelUtilisateur(email, matricule, role)));
    }

    private Utilisateur nouvelUtilisateur(String email, String matricule, Role role) {
        Utilisateur u = new Utilisateur();
        u.setNom("Isolation");
        u.setPrenom(role.name());
        u.setEmail(email);
        u.setMatricule(matricule);
        u.setRole(role);
        u.setMotDePasse(motDePasseService.hacher(MOT_DE_PASSE));
        u.setDoitChangerMdp(false);
        return u;
    }

    private UUID creerFerie() {
        return transactionTemplate.execute(s -> {
            JourFerie j = new JourFerie();
            j.setDate(FERIE_COMMUN);
            j.setLibelle("Fête interne " + suffixe);
            j.setOrigine(OrigineJourFerie.ENTREPRISE);
            return jourFerieRepository.save(j).getId();
        });
    }
}
