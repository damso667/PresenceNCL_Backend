package com.example.presencencl_backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_token", indexes = {
        @Index(name = "ix_refresh_token_utilisateur", columnList = "utilisateur_id"),
        @Index(name = "ix_refresh_token_famille", columnList = "famille")
})
@Getter
@Setter
@NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par RefreshToken.
 */
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    /** Hash SHA-256 (hexadecimal) du jeton : la valeur brute n'est jamais stockee. */
    @Column(name = "hash_jeton", nullable = false, unique = true, length = 64)
    private String hashJeton;

    /** Identifie la chaine de rotation issue d'une meme connexion. */
    @Column(nullable = false)
    private UUID famille;

    @Column(name = "appareil_id", length = 200)
    private String appareilId;

    @Column(name = "expire_le", nullable = false)
    private Instant expireLe;

    @Column(name = "utilise_le")
    private Instant utiliseLe;

    @Column(name = "revoque_le")
    private Instant revoqueLe;

    @CreationTimestamp
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;
}
