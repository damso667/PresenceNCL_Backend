package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "utilisateur", uniqueConstraints = {
        // l'email est enregistre en minuscules et le matricule en majuscules : l'unicite ignore donc la casse.
        // Unicite par entreprise : deux entreprises peuvent avoir un employe avec le meme email ou matricule.
        @UniqueConstraint(name = "ux_utilisateur_entreprise_email", columnNames = {"entreprise_id", "email"}),
        // PostgreSQL autorise plusieurs NULL : le matricule reste optionnel
        @UniqueConstraint(name = "ux_utilisateur_entreprise_matricule", columnNames = {"entreprise_id", "matricule"}),
        // un telephone ne peut etre lie qu'a un seul compte, toutes entreprises confondues
        // (empeche de pointer pour un collegue) : contrainte volontairement GLOBALE
        @UniqueConstraint(name = "ux_utilisateur_appareil", columnNames = "appareil_id")
})
@Getter
@Setter
@NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par Utilisateur.
 */
public class Utilisateur extends EntiteEntreprise {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Optionnel : tous les employes n'ont pas de matricule. Unique quand il est renseigne. */
    @Column(length = 30)
    private String matricule;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(nullable = false)
    private String email;

    @Column(name = "mot_de_passe", nullable = false, length = 100)
    private String motDePasse;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    // --- Informations professionnelles (toutes optionnelles)

    @Column(length = 30)
    private String telephone;

    @Column(length = 100)
    private String poste;

    @Column(length = 100)
    private String departement;

    /** Aucune absence ne sera comptee avant cette date. */
    @Column(name = "date_embauche")
    private LocalDate dateEmbauche;

    // --- Etat du compte

    /** Un compte n'est jamais supprime (l'historique des presences doit rester) : il est desactive. */
    @Column(nullable = false)
    private boolean actif = true;

    @Column(name = "desactive_le")
    private Instant desactiveLe;

    @Column(name = "motif_desactivation")
    private String motifDesactivation;

    @Column(name = "doit_changer_mdp", nullable = false)
    private boolean doitChangerMdp = true;

    @Column(name = "tentatives_echouees", nullable = false)
    private int tentativesEchouees;

    @Column(name = "verrouille_jusqu_a")
    private Instant verrouilleJusquA;

    /** Incremente pour invalider immediatement tous les access tokens deja emis. */
    @Column(name = "version_jeton", nullable = false)
    private int versionJeton;

    @Column(name = "appareil_id", length = 200)
    private String appareilId;

    @Column(name = "appareil_lie_le")
    private Instant appareilLieLe;

    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @UpdateTimestamp
    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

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

    public void delierAppareil() {
        appareilId = null;
        appareilLieLe = null;
    }
}
