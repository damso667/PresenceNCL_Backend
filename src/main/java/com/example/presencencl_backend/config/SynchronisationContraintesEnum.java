package com.example.presencencl_backend.config;

import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.ModelPart;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Remet a jour, a chaque demarrage, les contraintes SQL CHECK des colonnes enum.
 * <p>
 * Probleme corrige : a la creation d'une table, Hibernate ajoute "CHECK (colonne IN (valeurs de l'enum))", mais
 * {@code ddl-auto=update} ne met jamais cette liste a jour. Quand une valeur est ajoutee a un enum (par exemple une
 * nouvelle action d'audit a chaque module), la base refuse l'enregistrement.
 * <p>
 * Toutes les entites sont parcourues automatiquement : un nouvel enum dans un futur module est pris en charge sans
 * rien ajouter ici. La contrainte est conservee (la base reste protegee) mais avec la liste a jour.
 * Execute en premier, avant les autres initialisations qui ecrivent en base.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class SynchronisationContraintesEnum implements ApplicationRunner {

    private static final Pattern VALEUR_ENTRE_QUOTES = Pattern.compile("'([^']*)'");

    private final EntityManagerFactory entityManagerFactory;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    private record ColonneEnum(String table, String colonne, Set<String> valeurs) {

        String nomContrainte() {
            return table + "_" + colonne + "_check";
        }
    }

    @Override
    public void run(ApplicationArguments args) {
        for (ColonneEnum colonne : colonnesEnum()) {
            try {
                synchroniser(colonne);
            } catch (RuntimeException e) {
                log.error("Impossible de mettre à jour la contrainte {} : {}", colonne.nomContrainte(), e.getMessage());
            }
        }
    }

    private List<ColonneEnum> colonnesEnum() {
        List<ColonneEnum> colonnes = new ArrayList<>();
        entityManagerFactory.unwrap(SessionFactoryImplementor.class).getMappingMetamodel()
                .forEachEntityDescriptor(entite -> {
                    ajouterSiEnum(colonnes, entite.getIdentifierMapping());
                    entite.forEachAttributeMapping(attribut -> ajouterSiEnum(colonnes, attribut));
                });
        return colonnes;
    }

    private static void ajouterSiEnum(List<ColonneEnum> colonnes, ModelPart partie) {
        if (!(partie instanceof SelectableMapping colonne) || colonne.isFormula()) {
            return;
        }
        Class<?> type = partie.getJavaType().getJavaTypeClass();
        if (!type.isEnum()) {
            return;
        }
        Set<String> valeurs = Arrays.stream(type.getEnumConstants())
                .map(constante -> ((Enum<?>) constante).name())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        colonnes.add(new ColonneEnum(colonne.getContainingTableExpression(), colonne.getSelectionExpression(), valeurs));
    }

    /** Remplace la contrainte seulement si sa liste de valeurs differe de l'enum. */
    private void synchroniser(ColonneEnum colonne) {
        List<String> definitions = jdbcTemplate.queryForList(
                "select pg_get_constraintdef(c.oid) from pg_constraint c "
                        + "where c.conname = ? and c.conrelid = to_regclass(?)",
                String.class, colonne.nomContrainte(), colonne.table());
        if (!definitions.isEmpty() && valeursDe(definitions.get(0)).equals(colonne.valeurs())) {
            return;
        }

        String liste = colonne.valeurs().stream().map(v -> "'" + v + "'").collect(Collectors.joining(", "));
        transactionTemplate.executeWithoutResult(statut -> {
            jdbcTemplate.execute("alter table " + colonne.table()
                    + " drop constraint if exists " + colonne.nomContrainte());
            jdbcTemplate.execute("alter table " + colonne.table() + " add constraint " + colonne.nomContrainte()
                    + " check (" + colonne.colonne() + " in (" + liste + "))");
        });
        log.info("Contrainte {} mise à jour : {}", colonne.nomContrainte(), colonne.valeurs());
    }

    private static Set<String> valeursDe(String definition) {
        Set<String> valeurs = new LinkedHashSet<>();
        Matcher m = VALEUR_ENTRE_QUOTES.matcher(definition);
        while (m.find()) {
            valeurs.add(m.group(1));
        }
        return valeurs;
    }
}
