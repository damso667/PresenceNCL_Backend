package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.TypePointage;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** Événement immuable qui ajoute un pointage manquant ou remplace l'heure effective d'un pointage existant. */
@Entity @Table(name="correction_pointage", indexes={
        @Index(name="ix_correction_employe_date", columnList="utilisateur_id,date_locale,cree_le"),
        @Index(name="ix_correction_pointage_cible", columnList="pointage_cible_id,cree_le")})
@Getter @Setter @NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par CorrectionPointage.
 */
public class CorrectionPointage extends EntiteEntreprise {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="utilisateur_id", nullable=false)
    private Utilisateur utilisateur;
    @Column(name="date_locale", nullable=false) private LocalDate dateLocale;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) private TypePointage type;
    /** Null signifie qu'il s'agit d'un pointage manquant ajouté par l'administration. */
    @Column(name="pointage_cible_id") private UUID pointageCibleId;
    @Column(name="cible_est_correction", nullable=false) private boolean cibleEstCorrection;
    @Column(name="heure_corrigee", nullable=false) private LocalTime heureCorrigee;
    @Column(nullable=false, length=500) private String motif;
    @Column(name="admin_id", nullable=false) private UUID adminId;
    @Column(name="cree_le", nullable=false, updatable=false) private Instant creeLe=Instant.now();
}
