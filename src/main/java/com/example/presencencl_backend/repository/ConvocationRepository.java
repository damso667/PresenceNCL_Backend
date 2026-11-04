package com.example.presencencl_backend.repository;
import com.example.presencencl_backend.entity.Convocation;
import com.example.presencencl_backend.enumerate.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
/**
 * Dépôt Spring Data donnant accès aux données persistées par ConvocationRepository.
 */
public interface ConvocationRepository extends JpaRepository<Convocation, UUID> {
    boolean existsByUtilisateurIdAndDateTravailAndActiveTrue(UUID utilisateurId, LocalDate dateTravail);
    List<Convocation> findByDateTravailOrderByUtilisateurNomAsc(LocalDate dateTravail);
    List<Convocation> findByDateTravailBetweenAndActiveTrue(LocalDate debut, LocalDate fin);

    /** Console plateforme : comptes actifs d'un role convoques, par jour (filtre @TenantId). */
    @Query("select new com.example.presencencl_backend.repository.ComptageJour(c.dateTravail, count(distinct c.utilisateur.id)) "
            + "from Convocation c where c.active = true and c.utilisateur.actif = true and c.utilisateur.role = :role "
            + "and c.dateTravail between :debut and :fin group by c.dateTravail")
    List<ComptageJour> compterConvoquesParJour(@Param("role") Role role, @Param("debut") LocalDate debut,
                                               @Param("fin") LocalDate fin);
}
