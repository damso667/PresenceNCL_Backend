package com.example.presencencl_backend.architecture;

import com.example.presencencl_backend.config.GardeSchemaMonoEntreprise;
import com.example.presencencl_backend.config.RetentionJournalAudit;
import com.example.presencencl_backend.config.SynchronisationContraintesEnum;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import com.example.presencencl_backend.controller.PointageController;
import com.example.presencencl_backend.service.AuditService;
import com.example.presencencl_backend.service.BorneService;
import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.entity.EntiteEntreprise;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.JournalAudit;
import com.example.presencencl_backend.entity.RefreshToken;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import org.hibernate.annotations.TenantId;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regles qui protegent le cloisonnement par entreprise ({@code @TenantId}), verifiees sur le code compile
 * (sans base de donnees). Elles couvrent les cas que le filtre Hibernate ne protege PAS.
 */
class ArchitectureMultiEntrepriseTest {

    private static final String PAQUET = "com.example.presencencl_backend";

    /** Seules entites sans entreprise : la table des entreprises, les donnees d'authentification / audit global et
     *  le compte du proprietaire de la plateforme (console, hors de toute entreprise). */
    private static final Set<Class<?>> ENTITES_HORS_ENTREPRISE =
            Set.of(Entreprise.class, RefreshToken.class, JournalAudit.class, ComptePlateforme.class);

    /** Seules classes autorisees a parler SQL directement (hors filtre Hibernate). */
    private static final Set<Class<?>> ACCES_JDBC_AUTORISES = Set.of(SynchronisationContraintesEnum.class, GardeSchemaMonoEntreprise.class);

    /** Seuls fichiers autorises a lever le filtre d'entreprise (en plus de ContexteEntreprise qui le definit). */
    private static final Set<String> MODE_RACINE_AUTORISE = Set.of(
            "ContexteEntreprise.java", "AuthController.java", "InitialisationEntreprise.java");

    /** Seule classe autorisee a appeler n'importe quelle methode du journal d'audit. */
    private static final Set<Class<?>> JOURNAL_AUDIT_LIBRE = Set.of(AuditService.class);

    /**
     * Seules methodes du journal d'audit sans filtre d'entreprise (en plus de celle de la console plateforme) :
     * la purge de retention, GLOBALE par nature (meme duree de conservation pour toutes les entreprises et pour les
     * lignes sans entreprise). Elles ne renvoient que des identifiants ou un nombre de lignes, jamais le contenu du
     * journal, et ne peuvent etre appelees que par {@link #PURGE_JOURNAL_AUTORISEE}.
     */
    private static final Set<String> METHODES_PURGE_JOURNAL =
            Set.of("idsPurgeAnterieursA", "idsPurgeActionAnterieursA", "supprimerPurgeParIds");

    /** Seule classe autorisee a appeler les methodes de purge du journal d'audit (tache planifiee de retention). */
    private static final Set<Class<?>> PURGE_JOURNAL_AUTORISEE = Set.of(RetentionJournalAudit.class);

    /**
     * Seuls fichiers autorises a choisir l'entreprise d'une ligne d'audit (enregistrerPour) : l'authentification,
     * executee en mode racine. Partout ailleurs, l'entreprise est celle du contexte (enregistrer).
     */
    private static final Set<String> AUDIT_ENTREPRISE_EXPLICITE = Set.of("AuditService.java", "AuthService.java");

    private static List<Class<?>> classes;

    /** Sources de src/main/java, commentaires retires (chemin relatif -> code). */
    private static Map<String, String> sources;

    @BeforeAll
    static void lireLesSources() {
        Path racine = Path.of("src", "main", "java");
        assertThat(racine).as("le test doit s'executer depuis la racine du projet").isDirectory();
        sources = new LinkedHashMap<>();
        try (Stream<Path> fichiers = Files.walk(racine)) {
            for (Path fichier : fichiers.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
                sources.put(racine.relativize(fichier).toString().replace('\\', '/'),
                        sansCommentaires(Files.readString(fichier, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertThat(sources).as("la lecture doit trouver les sources de l'application").hasSizeGreaterThan(50);
    }

    @BeforeAll
    static void scanner() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(org.springframework.beans.factory.annotation.AnnotatedBeanDefinition definition) {
                return true; // interfaces et classes abstraites comprises
            }
        };
        scanner.addIncludeFilter((lecteur, fabrique) -> true);
        classes = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents(PAQUET)) {
            try {
                Class<?> classe = Class.forName(definition.getBeanClassName());
                if (!estClasseDeTest(classe)) {
                    classes.add(classe);
                }
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
        assertThat(classes).as("le scan doit trouver les classes de l'application").hasSizeGreaterThan(50);
    }

    @Test
    void toutesLesEntitesAppartiennentAUneEntrepriseSaufListeBlanche() {
        List<Class<?>> entites = classes.stream().filter(c -> c.isAnnotationPresent(Entity.class)).toList();
        assertThat(entites).hasSizeGreaterThanOrEqualTo(10);

        List<String> fautives = entites.stream()
                .filter(c -> !EntiteEntreprise.class.isAssignableFrom(c) && !ENTITES_HORS_ENTREPRISE.contains(c))
                .map(Class::getSimpleName)
                .toList();
        assertThat(fautives)
                .as("Entités sans entreprise : étendre EntiteEntreprise ou justifier l'ajout à la liste blanche")
                .isEmpty();
    }

    @Test
    void laBaseDesEntitesPorteLeTenantId() throws NoSuchFieldException {
        Field champ = EntiteEntreprise.class.getDeclaredField("entrepriseId");
        assertThat(champ.isAnnotationPresent(TenantId.class)).isTrue();
        assertThat(champ.getAnnotation(jakarta.persistence.Column.class).name()).isEqualTo("entreprise_id");
    }

    @Test
    void aucuneRequeteSqlNative() {
        List<String> fautives = new ArrayList<>();
        for (Method methode : methodesDeRepositories()) {
            Query requete = AnnotatedElementUtils.findMergedAnnotation(methode, Query.class);
            if (requete != null && requete.nativeQuery() || methode.isAnnotationPresent(NativeQuery.class)) {
                fautives.add(nom(methode));
            }
        }
        assertThat(fautives).as("Le SQL natif contourne le filtre d'entreprise").isEmpty();
    }

    @Test
    void lesModificationsEnMasseSurDesDonneesDEntrepriseFiltrentLEntreprise() {
        List<String> fautives = new ArrayList<>();
        for (Class<?> repository : repositories()) {
            Class<?> entite = ResolvableType.forClass(repository).as(Repository.class).resolveGeneric(0);
            if (entite == null || !EntiteEntreprise.class.isAssignableFrom(entite)) {
                continue;
            }
            for (Method methode : repository.getDeclaredMethods()) {
                if (!methode.isAnnotationPresent(Modifying.class)) {
                    continue;
                }
                Query requete = methode.getAnnotation(Query.class);
                if (requete == null || !requete.value().contains("entrepriseId")) {
                    fautives.add(nom(methode));
                }
            }
        }
        assertThat(fautives)
                .as("@Modifying : Hibernate ne filtre pas les mises à jour en masse, ajouter 'entrepriseId = :entrepriseId'")
                .isEmpty();
    }

    @Test
    void aucuneInitialisationNOuvreSaTransactionAvantLeContexte() {
        List<String> fautives = new ArrayList<>();
        for (Class<?> classe : classes) {
            if (!ApplicationRunner.class.isAssignableFrom(classe) || classe.isInterface()) {
                continue;
            }
            if (estTransactionnel(classe)) {
                fautives.add(classe.getSimpleName());
            }
            for (Method methode : classe.getDeclaredMethods()) {
                if (methode.getName().equals("run") && estTransactionnel(methode)) {
                    fautives.add(nom(methode));
                }
            }
        }
        assertThat(fautives)
                .as("ApplicationRunner.run ne doit pas être @Transactional : poser le contexte puis TransactionTemplate")
                .isEmpty();
    }

    @Test
    void accesJdbcDirectLimiteALaListeBlanche() {
        Set<Class<?>> typesSql = Set.of(JdbcTemplate.class, NamedParameterJdbcTemplate.class, DataSource.class);
        List<String> fautives = new ArrayList<>();
        for (Class<?> classe : classes) {
            if (ACCES_JDBC_AUTORISES.contains(classe)) {
                continue;
            }
            for (Field champ : classe.getDeclaredFields()) {
                if (typesSql.contains(champ.getType()) || champ.getType() == EntityManager.class) {
                    fautives.add(classe.getSimpleName() + "." + champ.getName());
                }
            }
        }
        assertThat(fautives)
                .as("JdbcTemplate / DataSource / EntityManager contournent ou fragilisent le filtre d'entreprise")
                .isEmpty();
    }

    // ------------------------------------------------------------------ regles sur les sources (module 2)

    @Test
    void aucunAccesParReferenceSansLecture() {
        // getReference / getOne / getById fabriquent un proxy sans requete : aucun filtre d'entreprise ne s'applique
        List<String> interdits = List.of("getReferenceById(", "getReference(", ".getOne(", ".getById(");
        List<String> fautives = new ArrayList<>();
        sources.forEach((fichier, code) -> interdits.stream()
                .filter(code::contains)
                .forEach(motif -> fautives.add(fichier + " : " + motif)));
        assertThat(fautives).as("Charger l'entité avec findById (filtré) au lieu d'une référence").isEmpty();
    }

    @Test
    void leModeRacineEstLimiteALaListeBlanche() {
        Set<String> utilisateurs = new TreeSet<>();
        sources.forEach((fichier, code) -> {
            if (code.contains("enModeRacine(")) {
                utilisateurs.add(fichier.substring(fichier.lastIndexOf('/') + 1));
            }
        });
        assertThat(utilisateurs).as("témoin : le mode racine est bien détecté").contains("AuthController.java");
        assertThat(utilisateurs)
                .as("enModeRacine lève tout filtre d'entreprise : réservé à l'authentification et à l'amorçage")
                .isSubsetOf(MODE_RACINE_AUTORISE);
    }

    @Test
    void lEntrepriseDUneLigneDAuditNEstChoisieQueParLAuthentification() {
        Set<String> utilisateurs = new TreeSet<>();
        sources.forEach((fichier, code) -> {
            if (code.contains("enregistrerPour(")) {
                utilisateurs.add(fichier.substring(fichier.lastIndexOf('/') + 1));
            }
        });
        assertThat(utilisateurs).as("témoin : l'usage d'AuthService est bien détecté").contains("AuthService.java");
        assertThat(utilisateurs)
                .as("enregistrerPour écrit dans le journal d'une entreprise choisie : réservé à AuthService "
                        + "(ailleurs, utiliser enregistrer, qui prend l'entreprise du contexte)")
                .isSubsetOf(AUDIT_ENTREPRISE_EXPLICITE);
    }

    @Test
    void aucuneTransactionImbriqueeNiVerificationDuQrDansUneTransaction() {
        // REQUIRES_NEW tient deux connexions du pool (5) a la fois : quelques requetes simultanees bloqueraient l'appli
        List<String> fautives = new ArrayList<>();
        sources.forEach((fichier, code) -> {
            if (code.contains("REQUIRES_NEW") || code.contains("NESTED")) {
                fautives.add(fichier);
            }
        });
        assertThat(fautives).as("Pas de transaction imbriquée : journaliser hors transaction").isEmpty();

        // la verification du QR (et l'audit d'un refus) se fait hors transaction, avant celle du pointage
        for (Class<?> classe : List.of(BorneService.class, PointageController.class, AuditService.class)) {
            assertThat(estTransactionnel(classe)).as(classe.getSimpleName()).isFalse();
            for (Method methode : classe.getDeclaredMethods()) {
                assertThat(estTransactionnel(methode)).as(nom(methode)).isFalse();
            }
        }
    }

    @Test
    void leJournalDAuditNEstLuQueParEntreprise() {
        List<String> fautives = new ArrayList<>();
        int appelsVus = 0;
        for (Class<?> classe : classes) {
            for (Field champ : classe.getDeclaredFields()) {
                if (champ.getType() != JournalAuditRepository.class || JOURNAL_AUDIT_LIBRE.contains(classe)) {
                    continue;
                }
                String code = sourceDe(classe);
                Matcher appel = Pattern.compile("\\b" + Pattern.quote(champ.getName()) + "\\s*\\.\\s*(\\w+)\\s*\\(")
                        .matcher(code);
                while (appel.find()) {
                    appelsVus++;
                    String methode = appel.group(1);
                    boolean purgeAutorisee = METHODES_PURGE_JOURNAL.contains(methode)
                            && PURGE_JOURNAL_AUTORISEE.contains(classe);
                    if (!methode.equals("save") && !methode.startsWith("findByEntrepriseId") && !purgeAutorisee) {
                        fautives.add(classe.getSimpleName() + " : " + champ.getName() + "." + methode);
                    }
                }
            }
        }
        assertThat(appelsVus).as("témoin : l'historique d'EmployeService est bien détecté").isPositive();
        assertThat(fautives)
                .as("JournalAudit n'est pas filtré par Hibernate : n'utiliser que findByEntrepriseId… (ou passer par AuditService)")
                .isEmpty();
    }

    @Test
    void toutesLesMethodesDuJournalDAuditFiltrentLEntreprise() {
        Pattern deriveeFiltree = Pattern.compile("^(find|count|exists|delete|read|get|query|search|stream)\\w*?ByEntrepriseId.*");
        List<String> fautives = new ArrayList<>();
        Method[] methodes = JournalAuditRepository.class.getDeclaredMethods();
        assertThat(methodes).isNotEmpty();
        for (Method methode : methodes) {
            if (METHODES_PURGE_JOURNAL.contains(methode.getName())) {
                continue; // purge globale de retention, justifiee ci-dessus et controlee par le test suivant
            }
            Query requete = methode.getAnnotation(Query.class);
            boolean filtree = requete != null
                    ? requete.value().contains("entrepriseId")
                    : deriveeFiltree.matcher(methode.getName()).matches();
            if (!filtree) {
                fautives.add(nom(methode));
            }
        }
        assertThat(fautives).as("Chaque méthode de JournalAuditRepository doit porter sur une entreprise").isEmpty();
    }

    @Test
    void laPurgeGlobaleDuJournalNeRenvoieAucunContenuEtEstReserveeALaRetention() {
        Map<String, Method> methodes = Arrays.stream(JournalAuditRepository.class.getDeclaredMethods())
                .filter(m -> METHODES_PURGE_JOURNAL.contains(m.getName()))
                .collect(Collectors.toMap(Method::getName, m -> m));
        assertThat(methodes.keySet()).as("liste blanche à jour").isEqualTo(METHODES_PURGE_JOURNAL);
        methodes.values().forEach(m -> assertThat(m.getReturnType())
                .as(nom(m) + " : identifiants ou nombre de lignes seulement, jamais le contenu du journal")
                .isIn(List.class, int.class));

        String retention = sourceDe(RetentionJournalAudit.class);
        assertThat(METHODES_PURGE_JOURNAL).as("témoin : la rétention appelle bien les méthodes de purge")
                .allMatch(methode -> retention.contains("." + methode + "("));
        List<String> autres = new ArrayList<>();
        sources.forEach((fichier, code) -> METHODES_PURGE_JOURNAL.stream()
                .filter(methode -> code.contains("." + methode + "("))
                .filter(methode -> !fichier.endsWith("/RetentionJournalAudit.java"))
                .forEach(methode -> autres.add(fichier + " : " + methode)));
        assertThat(autres).as("Purge globale du journal : réservée à RetentionJournalAudit").isEmpty();
    }

    // ------------------------------------------------------------------ outils

    private static String sourceDe(Class<?> classe) {
        Class<?> principale = classe;
        while (principale.getEnclosingClass() != null) {
            principale = principale.getEnclosingClass();
        }
        String chemin = principale.getName().replace('.', '/') + ".java";
        String code = sources.get(chemin);
        assertThat(code).as("source introuvable : " + chemin).isNotNull();
        return code;
    }

    /**
     * Remplace commentaires par des espaces, en respectant chaines, caracteres et blocs de texte
     * (« /api/admin/** » dans une chaine n'ouvre pas de commentaire).
     */
    static String sansCommentaires(String code) {
        StringBuilder resultat = new StringBuilder(code.length());
        int i = 0;
        int n = code.length();
        while (i < n) {
            char c = code.charAt(i);
            char suivant = i + 1 < n ? code.charAt(i + 1) : '\0';
            if (c == '/' && suivant == '/') {
                while (i < n && code.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && suivant == '*') {
                int fin = code.indexOf("*/", i + 2);
                i = fin < 0 ? n : fin + 2;
                resultat.append(' ');
            } else if (code.startsWith("\"\"\"", i)) {
                int fin = code.indexOf("\"\"\"", i + 3);
                int arret = fin < 0 ? n : fin + 3;
                resultat.append(code, i, arret);
                i = arret;
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < n && code.charAt(j) != c && code.charAt(j) != '\n') {
                    j += code.charAt(j) == '\\' ? 2 : 1;
                }
                int arret = Math.min(j + 1, n);
                resultat.append(code, i, arret);
                i = arret;
            } else {
                resultat.append(c);
                i++;
            }
        }
        return resultat.toString();
    }

    private static List<Class<?>> repositories() {
        return classes.stream()
                .filter(c -> c.isInterface() && Repository.class.isAssignableFrom(c))
                .toList();
    }

    private static List<Method> methodesDeRepositories() {
        return repositories().stream()
                .flatMap(r -> Arrays.stream(r.getDeclaredMethods()))
                .collect(Collectors.toList());
    }

    private static boolean estTransactionnel(java.lang.reflect.AnnotatedElement element) {
        return AnnotatedElementUtils.hasAnnotation(element, org.springframework.transaction.annotation.Transactional.class)
                || AnnotatedElementUtils.hasAnnotation(element, jakarta.transaction.Transactional.class);
    }

    /** Seul le code de l'application est controle (les tests ont le droit d'utiliser JdbcTemplate). */
    private static boolean estClasseDeTest(Class<?> classe) {
        var source = classe.getProtectionDomain().getCodeSource();
        return source != null && source.getLocation().toString().contains("test-classes");
    }

    private static String nom(Method methode) {
        return methode.getDeclaringClass().getSimpleName() + "." + methode.getName();
    }
}
