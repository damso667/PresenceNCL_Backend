package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.ActionAudit;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "journal_audit", indexes = {
        @Index(name = "ix_journal_audit_horodatage", columnList = "horodatage"),
        @Index(name = "ix_journal_audit_cible", columnList = "cible_id")
})
@Getter
@Setter
@NoArgsConstructor
/**
 * Entité JPA représentant les données persistées par JournalAudit.
 */
public class JournalAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant horodatage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 60)
    private ActionAudit action;

    @Column(name = "acteur_id")
    private UUID acteurId;

    @Column(name = "cible_id")
    private UUID cibleId;

    @Column(name = "adresse_ip", length = 64)
    private String adresseIp;

    @Column(columnDefinition = "text")
    private String details;
}
