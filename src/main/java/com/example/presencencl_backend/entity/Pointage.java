package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.StatutHoraire;
import com.example.presencencl_backend.enumerate.TypePointage;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "pointage", uniqueConstraints = {
        @UniqueConstraint(name = "ux_pointage_requete", columnNames = "request_id"),
        @UniqueConstraint(name = "ux_pointage_qr_employe", columnNames = {"utilisateur_id", "qr_jti"})
}, indexes = @Index(name = "ix_pointage_utilisateur_date", columnList = "utilisateur_id,date_locale,horodatage"))
@Getter @Setter @NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par Pointage.
 */
public class Pointage extends EntiteEntreprise {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;
    @Column(name = "date_locale", nullable = false)
    private LocalDate dateLocale;
    @Column(nullable = false)
    private Instant horodatage;
    @Column(name = "heure_locale", nullable = false)
    private LocalTime heureLocale;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10)
    private TypePointage type;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private StatutHoraire statut;
    @Column(nullable = false)
    private long minutes;
    @Column(length = 500)
    private String explication;
    @Column(name = "qr_jti", nullable = false, length = 36)
    private String qrJti;
    @Column(name = "request_id", nullable = false)
    private UUID requestId;
}
