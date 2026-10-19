package com.example.presencencl_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Parametres generaux de l'entreprise. Une seule ligne en base (id = 1), creee au demarrage.
 */
@Entity
@Table(name = "parametres_entreprise")
@Getter
@Setter
@NoArgsConstructor
public class ParametresEntreprise {

    public static final short ID_UNIQUE = 1;

    @Id
    private Short id;

    /** Affiche en en-tete des rapports. */
    @Column(name = "nom_entreprise", length = 150)
    private String nomEntreprise;

    /** Toutes les heures de pointage sont interpretees dans ce fuseau (Cameroun : Africa/Douala). */
    @Column(name = "fuseau_horaire", nullable = false, length = 50)
    private String fuseauHoraire;

    /** Minutes apres l'heure de debut pendant lesquelles une arrivee reste "a l'heure". */
    @Column(name = "tolerance_retard_minutes", nullable = false)
    private int toleranceRetardMinutes;

    @UpdateTimestamp
    @Column(name = "modifie_le")
    private Instant modifieLe;

    @Version
    private Long version;
}
