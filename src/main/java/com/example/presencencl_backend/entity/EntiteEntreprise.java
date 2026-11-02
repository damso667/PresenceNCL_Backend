package com.example.presencencl_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import org.hibernate.annotations.TenantId;

import java.util.UUID;

/**
 * Base de toute donnee appartenant a une entreprise.
 * <p>
 * {@code @TenantId} : Hibernate renseigne {@code entreprise_id} a l'insertion avec l'entreprise du contexte
 * ({@link com.example.presencencl_backend.config.ContexteEntreprise}) et ajoute automatiquement
 * {@code entreprise_id = :entreprise} a toutes les lectures (findAll, findById, requetes derivees, JPQL, criteres).
 * Ne protege PAS le SQL natif, le JdbcTemplate ni les mises a jour en masse non filtrees (voir le test d'architecture).
 */
@MappedSuperclass
public abstract class EntiteEntreprise {

    @TenantId
    @Column(name = "entreprise_id", nullable = false, updatable = false)
    @Getter
    private UUID entrepriseId;

    /** Lecture seule : sert uniquement a creer la cle etrangere vers la table entreprise. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entreprise_id", insertable = false, updatable = false)
    private Entreprise entreprise;
}
