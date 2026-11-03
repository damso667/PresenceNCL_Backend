package com.example.presencencl_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Compte du proprietaire de la plateforme (console SaaS : creation, suspension et suivi des entreprises).
 * <p>
 * Volontairement HORS entreprise (pas de {@code @TenantId}) : ce compte n'appartient a aucune entreprise et ne peut
 * jamais se connecter a l'espace d'une entreprise (jetons d'une autre famille, voir JwtConfig).
 */
@Entity
@Table(name = "compte_plateforme",
        uniqueConstraints = @UniqueConstraint(name = "ux_compte_plateforme_email", columnNames = "email"))
@Getter
@Setter
@NoArgsConstructor
public class ComptePlateforme {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter(AccessLevel.NONE)
    private UUID id;

    /** Enregistre en minuscules. */
    @Column(nullable = false)
    private String email;

    /** Hash BCrypt (prefixe {bcrypt}). */
    @Column(name = "mot_de_passe", nullable = false, length = 100)
    private String motDePasse;

    @Column(nullable = false)
    private boolean actif = true;

    /** Incremente pour invalider immediatement tous les jetons deja emis (deconnexion, changement de mot de passe). */
    @Column(name = "version_jeton", nullable = false)
    private int versionJeton;

    @Column(name = "tentatives_echouees", nullable = false)
    private int tentativesEchouees;

    @Column(name = "verrouille_jusqu_a")
    private Instant verrouilleJusquA;

    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @Version
    private Long version;

    public boolean estVerrouille(Instant maintenant) {
        return verrouilleJusquA != null && verrouilleJusquA.isAfter(maintenant);
    }

    public void reinitialiserTentatives() {
        tentativesEchouees = 0;
        verrouilleJusquA = null;
    }

    public void invaliderSessions() {
        versionJeton++;
    }
}
