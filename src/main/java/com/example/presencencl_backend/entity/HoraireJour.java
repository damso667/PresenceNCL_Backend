package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.TypeJour;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalTime;

/**
 * Horaire d'un jour de la semaine (7 lignes en base, creees au demarrage), commun a tous les employes.
 * Pour un jour de REPOS, toutes les heures sont nulles.
 */
@Entity
@Table(name = "horaire_jour")
@Getter
@Setter
@NoArgsConstructor
public class HoraireJour {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private JourSemaine jour;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_jour", nullable = false, length = 20)
    private TypeJour typeJour;

    @Column(name = "heure_debut")
    private LocalTime heureDebut;

    @Column(name = "heure_fin")
    private LocalTime heureFin;

    @Column(name = "pause_debut")
    private LocalTime pauseDebut;

    @Column(name = "pause_fin")
    private LocalTime pauseFin;

    /** Apres cette heure, l'arrivee est refusee. Si vide : jusqu'a l'heure de fin. */
    @Column(name = "heure_limite_arrivee")
    private LocalTime heureLimiteArrivee;

    @UpdateTimestamp
    @Column(name = "modifie_le")
    private Instant modifieLe;

    @Version
    private Long version;

    public HoraireJour(JourSemaine jour, TypeJour typeJour) {
        this.jour = jour;
        this.typeJour = typeJour;
    }

    /** Heure au-dela de laquelle une arrivee est refusee. */
    public LocalTime limiteArriveeEffective() {
        return heureLimiteArrivee != null ? heureLimiteArrivee : heureFin;
    }
}
