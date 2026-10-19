package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.PeriodeAbsence;
import com.example.presencencl_backend.enumerate.StatutPeriodeAbsence;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par PeriodeAbsenceRepository.
 */

public interface PeriodeAbsenceRepository extends JpaRepository<PeriodeAbsence, UUID> {

    @Query("select p from PeriodeAbsence p where p.utilisateur.id = :uid and p.dateDebut <= :date " +
            "and p.dateFin >= :date and p.statut = :statut order by p.creeLe desc")
    List<PeriodeAbsence> pourUtilisateurEtDate(@Param("uid") UUID utilisateurId,
                                               @Param("date") LocalDate date,
                                               @Param("statut") StatutPeriodeAbsence statut);

    @Query("select p from PeriodeAbsence p join fetch p.utilisateur where p.dateDebut <= :fin " +
            "and p.dateFin >= :debut and p.statut = :statut order by p.dateDebut, p.creeLe")
    List<PeriodeAbsence> approuveesDansPlage(@Param("debut") LocalDate debut, @Param("fin") LocalDate fin,
                                             @Param("statut") StatutPeriodeAbsence statut);

    @Query("select p from PeriodeAbsence p join fetch p.utilisateur " +
            "where p.utilisateur.id = :uid order by p.dateDebut desc, p.creeLe desc")
    List<PeriodeAbsence> pourUtilisateur(@Param("uid") UUID utilisateurId);

    @Query("select p from PeriodeAbsence p join fetch p.utilisateur " +
            "where p.utilisateur.id = :uid and p.dateDebut <= :fin and p.dateFin >= :debut " +
            "and p.statut in :statuts order by p.dateDebut, p.creeLe")
    List<PeriodeAbsence> chevauchantPourUtilisateur(@Param("uid") UUID utilisateurId,
                                                    @Param("debut") LocalDate debut,
                                                    @Param("fin") LocalDate fin,
                                                    @Param("statuts") List<StatutPeriodeAbsence> statuts);

    @Query("select p from PeriodeAbsence p join fetch p.utilisateur " +
            "where p.dateDebut <= :fin and p.dateFin >= :debut " +
            "and (:statut is null or p.statut = :statut) " +
            "and (:utilisateurId is null or p.utilisateur.id = :utilisateurId)")
    Page<PeriodeAbsence> rechercherAdmin(@Param("debut") LocalDate debut,
                                         @Param("fin") LocalDate fin,
                                         @Param("statut") StatutPeriodeAbsence statut,
                                         @Param("utilisateurId") UUID utilisateurId,
                                         Pageable pageable);

    @Query("select p from PeriodeAbsence p join fetch p.utilisateur where p.id = :id")
    Optional<PeriodeAbsence> trouverAvecUtilisateur(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PeriodeAbsence p join fetch p.utilisateur where p.id = :id")
    Optional<PeriodeAbsence> verrouillerAvecUtilisateur(@Param("id") UUID id);
}

