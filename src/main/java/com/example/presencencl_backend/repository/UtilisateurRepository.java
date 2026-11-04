package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.entity.Utilisateur;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par UtilisateurRepository.
 */

public interface UtilisateurRepository extends JpaRepository<Utilisateur, UUID>, JpaSpecificationExecutor<Utilisateur> {

    Optional<Utilisateur> findByEmailIgnoreCase(String email);

    Optional<Utilisateur> findByMatriculeIgnoreCase(String matricule);

    /** Connexion (mode racine) : filtre explicite sur l'entreprise visée par le code (ou l'entreprise historique). */
    List<Utilisateur> findByEntrepriseIdAndEmailIgnoreCase(UUID entrepriseId, String email);

    /** Connexion (mode racine) : filtre explicite sur l'entreprise visée par le code (ou l'entreprise historique). */
    List<Utilisateur> findByEntrepriseIdAndMatriculeIgnoreCase(UUID entrepriseId, String matricule);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByMatriculeIgnoreCase(String matricule);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

    boolean existsByMatriculeIgnoreCaseAndIdNot(String matricule, UUID id);

    boolean existsByRole(Role role);

    List<Utilisateur> findByRoleOrderByNomAscPrenomAsc(Role role);
    List<Utilisateur> findByRoleAndActifTrueOrderByNomAscPrenomAsc(Role role);

    boolean existsByAppareilIdAndIdNot(String appareilId, UUID id);

    /** Console plateforme : comptes actifs d'un role dans l'entreprise courante (filtre @TenantId). */
    long countByRoleAndActifTrue(Role role);

    /** Console plateforme : derniere connexion d'un compte de l'entreprise courante (filtre @TenantId). */
    @Query("select max(u.derniereConnexion) from Utilisateur u")
    Optional<Instant> derniereConnexion();

    /** Console plateforme : debut du suivi des comptes actifs d'un role (filtre @TenantId), sans donnee personnelle. */
    @Query("select new com.example.presencencl_backend.repository.DebutSuivi(u.dateEmbauche, u.creeLe) "
            + "from Utilisateur u where u.role = :role and u.actif = true")
    List<DebutSuivi> debutsSuiviActifs(@Param("role") Role role);

    /** Sérialise la création et l'approbation de périodes d'absence pour le même employé. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Utilisateur u where u.id = :id")
    Optional<Utilisateur> verrouillerParId(@Param("id") UUID id);

    /**
     * Verrouille les administrateurs actifs (toujours dans le meme ordre pour eviter un interblocage) :
     * deux admins qui se desactivent mutuellement en meme temps ne peuvent pas laisser l'application sans admin.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Utilisateur u where u.role = :role and u.actif = true order by u.id")
    List<Utilisateur> verrouillerActifsParRole(@Param("role") Role role);
}
