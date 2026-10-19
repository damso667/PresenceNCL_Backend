package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data donnant accès aux données persistées par RefreshTokenRepository.
 */

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /** Verrou en ecriture : deux rafraichissements simultanes du meme jeton ne peuvent pas passer tous les deux. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByHashJeton(String hashJeton);

    @Modifying
    @Query("update RefreshToken r set r.revoqueLe = :maintenant where r.famille = :famille and r.revoqueLe is null")
    int revoquerFamille(@Param("famille") UUID famille, @Param("maintenant") Instant maintenant);

    @Modifying
    @Query("update RefreshToken r set r.revoqueLe = :maintenant where r.utilisateur.id = :utilisateurId and r.revoqueLe is null")
    int revoquerToutPourUtilisateur(@Param("utilisateurId") UUID utilisateurId, @Param("maintenant") Instant maintenant);
}
