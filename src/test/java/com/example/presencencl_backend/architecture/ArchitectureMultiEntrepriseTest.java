package com.example.presencencl_backend.architecture;

import com.example.presencencl_backend.config.GardeSchemaMonoEntreprise;
import com.example.presencencl_backend.config.SynchronisationContraintesEnum;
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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regles qui protegent le cloisonnement par entreprise ({@code @TenantId}), verifiees sur le code compile
 * (sans base de donnees). Elles couvrent les cas que le filtre Hibernate ne protege PAS.
 */
class ArchitectureMultiEntrepriseTest {

    private static final String PAQUET = "com.example.presencencl_backend";

    /** Seules entites sans entreprise : la table des entreprises et les donnees d'authentification / audit global. */
    private static final Set<Class<?>> ENTITES_HORS_ENTREPRISE = Set.of(Entreprise.class, RefreshToken.class, JournalAudit.class);

    /** Seules classes autorisees a parler SQL directement (hors filtre Hibernate). */
    private static final Set<Class<?>> ACCES_JDBC_AUTORISES = Set.of(SynchronisationContraintesEnum.class, GardeSchemaMonoEntreprise.class);

    private static List<Class<?>> classes;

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

    // ------------------------------------------------------------------ outils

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
