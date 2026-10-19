package com.example.presencencl_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** Jour férié de l'entreprise, saisi par l'administration (pas de calendrier annuel codé en dur). */
@Entity
@Table(name = "jour_ferie", uniqueConstraints =
        @UniqueConstraint(name = "ux_jour_ferie_date", columnNames = "date_ferie"))
@Getter
@Setter
@NoArgsConstructor
public class JourFerie {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "date_ferie", nullable = false)
    private LocalDate date;

    @Column(nullable = false, length = 120)
    private String libelle;

    @Column(nullable = false)
    private boolean actif = true;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @UpdateTimestamp
    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    @Version
    private Long version;
}
