package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.OrigineJourFerie;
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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Jour ferie : officiel au Cameroun (genere automatiquement chaque annee) ou propre a l'entreprise (saisi par l'admin).
 * Un jour genere garde son code et son annee : s'il est deplace ou desactive par l'admin, il n'est jamais recree.
 */
@Entity
@Table(name = "jour_ferie", uniqueConstraints = {
        @UniqueConstraint(name = "ux_jour_ferie_entreprise_date", columnNames = {"entreprise_id", "date_ferie"}),
        @UniqueConstraint(name = "ux_jour_ferie_entreprise_code_annee", columnNames = {"entreprise_id", "code", "annee"})
})
@Getter
@Setter
@NoArgsConstructor
public class JourFerie extends EntiteEntreprise {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "date_ferie", nullable = false)
    private LocalDate date;

    @Column(nullable = false, length = 120)
    private String libelle;

    @Column(nullable = false)
    private boolean actif = true;

    /** Nullable en base (heritage de l'ancienne version) ; toujours renseignee par l'application. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OrigineJourFerie origine = OrigineJourFerie.ENTREPRISE;

    /** Identifiant du jour officiel genere (ex : FETE_NATIONALE). Null pour une saisie manuelle. */
    @Column(length = 40)
    private String code;

    /** Annee de generation, avec le code. Null pour une saisie manuelle. */
    private Integer annee;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @UpdateTimestamp
    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    @Version
    private Long version;

    public boolean estGenereAutomatiquement() {
        return code != null;
    }
}
