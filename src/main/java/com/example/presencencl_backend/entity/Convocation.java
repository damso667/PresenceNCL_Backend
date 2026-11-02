package com.example.presencencl_backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity @Table(name="convocation", uniqueConstraints=@UniqueConstraint(name="ux_convocation_employe_date", columnNames={"utilisateur_id","date_travail"}))
@Getter @Setter @NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par Convocation.
 */
public class Convocation extends EntiteEntreprise {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="utilisateur_id", nullable=false) private Utilisateur utilisateur;
    @Column(name="date_travail", nullable=false) private LocalDate dateTravail;
    @Column(nullable=false) private boolean active=true;
    @Column(nullable=false, updatable=false) private Instant creeLe=Instant.now();
    @Column(name="cree_par", nullable=false, updatable=false) private UUID creePar;
}
