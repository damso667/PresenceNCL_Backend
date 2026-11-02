package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.StatutEntreprise;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Entreprise cliente (SaaS). Reprend les anciens parametres generaux (nom, fuseau, tolerance de retard).
 * <p>
 * Ce n'est PAS une donnee d'entreprise filtree par {@code @TenantId} : c'est la table de reference vers laquelle
 * pointe la colonne {@code entreprise_id} de toutes les donnees metier.
 */
@Entity
@Table(name = "entreprise",
        uniqueConstraints = @UniqueConstraint(name = "ux_entreprise_code", columnNames = "code"),
        // les deux identifiants reserves du contexte (ContexteEntreprise.FERME et RACINE) ne peuvent jamais
        // designer une vraie entreprise
        check = @CheckConstraint(name = "ck_entreprise_id_non_reserve", constraint =
                "id <> '00000000-0000-0000-0000-000000000000' and id <> 'ffffffff-ffff-ffff-ffff-ffffffffffff'"))
@Getter
@Setter
@NoArgsConstructor
public class Entreprise {

    /** Genere par Hibernate, jamais modifiable par le code. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter(AccessLevel.NONE)
    private UUID id;

    /** Code court saisi a la connexion (module 2), en majuscules. Ex : NCL. */
    @Column(nullable = false, length = 30)
    private String code;

    /** Affiche en en-tete des rapports. */
    @Column(length = 150)
    private String nom;

    /** Toutes les heures de pointage sont interpretees dans ce fuseau (Cameroun : Africa/Douala). */
    @Column(name = "fuseau_horaire", nullable = false, length = 50)
    private String fuseauHoraire;

    /** Minutes apres l'heure de debut pendant lesquelles une arrivee reste "a l'heure". */
    @Column(name = "tolerance_retard_minutes", nullable = false)
    private int toleranceRetardMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutEntreprise statut = StatutEntreprise.ACTIVE;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @UpdateTimestamp
    @Column(name = "modifie_le")
    private Instant modifieLe;

    @Version
    private Long version;
}
