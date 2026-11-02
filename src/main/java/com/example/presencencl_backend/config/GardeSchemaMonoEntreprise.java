package com.example.presencencl_backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Refuse de demarrer sur une base de l'ancienne version mono-entreprise.
 * <p>
 * Cette version ne migre pas les donnees : la base doit etre videe avant le deploiement (voir
 * db/LISEZMOI-MISE-EN-LIGNE-SAAS-M1.md). Si on oubliait, {@code ddl-auto=update} tenterait d'ajouter
 * {@code entreprise_id NOT NULL} a des tables remplies et laisserait un schema incoherent. Cette garde s'execute
 * en JDBC, AVANT la creation de l'EntityManagerFactory (voir ConfigurationMultiEntreprise).
 * <p>
 * Base vide ou deja au nouveau format : demarrage normal.
 */
@Slf4j
public class GardeSchemaMonoEntreprise implements InitializingBean {

    static final String MESSAGE = "Base de l'ancienne version mono-entreprise détectée : videz la base "
            + "(voir LISEZMOI) avant de déployer cette version";

    private static final String TABLE_EXISTE = "select exists(select 1 from information_schema.tables "
            + "where table_schema = ? and table_name = 'utilisateur')";
    private static final String COLONNE_EXISTE = "select exists(select 1 from information_schema.columns "
            + "where table_schema = ? and table_name = 'utilisateur' and column_name = 'entreprise_id')";

    private final DataSource dataSource;

    public GardeSchemaMonoEntreprise(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void afterPropertiesSet() {
        try (Connection connexion = dataSource.getConnection()) {
            verifier(connexion, schemaCourant(connexion));
        } catch (SQLException e) {
            throw new IllegalStateException("Impossible de vérifier le schéma de la base", e);
        }
    }

    /** Leve une exception si le schema contient la table utilisateur sans la colonne entreprise_id. */
    static void verifier(Connection connexion, String schema) throws SQLException {
        if (estAncienSchema(connexion, schema)) {
            log.error(MESSAGE);
            throw new IllegalStateException(MESSAGE);
        }
    }

    static boolean estAncienSchema(Connection connexion, String schema) throws SQLException {
        return existe(connexion, TABLE_EXISTE, schema) && !existe(connexion, COLONNE_EXISTE, schema);
    }

    private static String schemaCourant(Connection connexion) throws SQLException {
        try (PreparedStatement requete = connexion.prepareStatement("select current_schema()");
             ResultSet resultat = requete.executeQuery()) {
            return resultat.next() && resultat.getString(1) != null ? resultat.getString(1) : "public";
        }
    }

    private static boolean existe(Connection connexion, String sql, String schema) throws SQLException {
        try (PreparedStatement requete = connexion.prepareStatement(sql)) {
            requete.setString(1, schema);
            try (ResultSet resultat = requete.executeQuery()) {
                return resultat.next() && resultat.getBoolean(1);
            }
        }
    }
}
