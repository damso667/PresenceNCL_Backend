package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.NatureAbsence;
import com.example.presencencl_backend.enumerate.OriginePeriodeAbsence;
import com.example.presencencl_backend.enumerate.PeriodeJournee;
import com.example.presencencl_backend.enumerate.StatutPeriodeAbsence;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Demande de congé ou absence justifiée, avec décision et provenance conservées. */
@Entity
@Table(name = "periode_absence", indexes = {
        @Index(name = "ix_periode_absence_utilisateur_dates", columnList = "utilisateur_id, date_debut, date_fin"),
        @Index(name = "ix_periode_absence_statut", columnList = "statut")
})
@Getter
@Setter
@NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par PeriodeAbsence.
 */
public class PeriodeAbsence extends EntiteEntreprise {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NatureAbsence nature;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatutPeriodeAbsence statut;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PeriodeJournee periodeJournee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OriginePeriodeAbsence origine;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    /** Motif bref, sans donnée médicale détaillée. */
    @Column(length = 120)
    private String motif;

    @Column(length = 500)
    private String commentaire;

    @Column(name = "decide_par")
    private UUID decidePar;

    @Column(name = "decide_le")
    private Instant decideLe;

    @Column(name = "commentaire_decision", length = 500)
    private String commentaireDecision;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @UpdateTimestamp
    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    @Version
    private Long version;
}

