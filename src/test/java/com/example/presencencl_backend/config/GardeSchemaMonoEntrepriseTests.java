package com.example.presencencl_backend.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Garde de demarrage : une base de l'ancienne version (table utilisateur sans entreprise_id) est refusee.
 * L'ancien schema est simule dans un schema PostgreSQL isole, supprime a la fin.
 * Base PostgreSQL jetable de la CI uniquement (jamais Supabase) : desactive hors CI.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@EnabledIfEnvironmentVariable(named = "CI", matches = "true",
        disabledReason = "Nécessite la base PostgreSQL de test de la CI GitHub")
class GardeSchemaMonoEntrepriseTests {

    private static final String SCHEMA = "garde_ancienne_version";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void surLaBaseJetableUniquement() {
        assertThat(jdbcTemplate.queryForObject("select current_database()", String.class))
                .isEqualTo("presencencl_test");
    }

    @Test
    void refuseUnSchemaMonoEntrepriseEtAccepteUnSchemaVideOuMigre() throws Exception {
        jdbcTemplate.execute("drop schema if exists " + SCHEMA + " cascade");
        jdbcTemplate.execute("create schema " + SCHEMA);
        try (Connection connexion = dataSource.getConnection()) {
            // schema vide : demarrage autorise
            assertThatCode(() -> GardeSchemaMonoEntreprise.verifier(connexion, SCHEMA)).doesNotThrowAnyException();

            // ancienne version : table utilisateur sans entreprise_id
            jdbcTemplate.execute("create table " + SCHEMA + ".utilisateur (id uuid primary key, email varchar(255))");
            assertThatThrownBy(() -> GardeSchemaMonoEntreprise.verifier(connexion, SCHEMA))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ancienne version mono-entreprise")
                    .hasMessageContaining("videz la base");

            // nouvelle version : colonne presente
            jdbcTemplate.execute("alter table " + SCHEMA + ".utilisateur add column entreprise_id uuid");
            assertThatCode(() -> GardeSchemaMonoEntreprise.verifier(connexion, SCHEMA)).doesNotThrowAnyException();
        } finally {
            jdbcTemplate.execute("drop schema if exists " + SCHEMA + " cascade");
        }
    }

    @Test
    void leSchemaCreeParCetteVersionEstAccepte() {
        assertThatCode(() -> new GardeSchemaMonoEntreprise(dataSource).afterPropertiesSet()).doesNotThrowAnyException();
    }
}
