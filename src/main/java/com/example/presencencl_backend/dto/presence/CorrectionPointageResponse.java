package com.example.presencencl_backend.dto.presence;
import com.example.presencencl_backend.entity.CorrectionPointage;
import com.example.presencencl_backend.enumerate.TypePointage;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
/**
 * Composant du backend PresenceNCL chargé de CorrectionPointageResponse.
 */
public record CorrectionPointageResponse(UUID id, UUID utilisateurId, LocalDate date, TypePointage type,
        UUID pointageCibleId, boolean cibleEstCorrection, LocalTime heureCorrigee, String motif, UUID adminId, Instant creeLe) {
    public static CorrectionPointageResponse depuis(CorrectionPointage c) {
        return new CorrectionPointageResponse(c.getId(), c.getUtilisateur().getId(), c.getDateLocale(), c.getType(),
                c.getPointageCibleId(), c.isCibleEstCorrection(), c.getHeureCorrigee(), c.getMotif(), c.getAdminId(), c.getCreeLe());
    }
}
