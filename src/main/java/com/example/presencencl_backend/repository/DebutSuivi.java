package com.example.presencencl_backend.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Projection minimale pour les statistiques de la console : de quand date le suivi d'un employe actif.
 * Le suivi commence a la plus tardive de la date d'embauche et du jour de creation du compte (meme regle que
 * {@code PresenceService}, sans l'exception du compte cree apres l'heure de debut).
 */
public record DebutSuivi(LocalDate dateEmbauche, Instant creeLe) {

    public LocalDate debut(ZoneId fuseau) {
        LocalDate creation = creeLe == null ? null : creeLe.atZone(fuseau).toLocalDate();
        if (dateEmbauche == null) {
            return creation;
        }
        return creation == null || dateEmbauche.isAfter(creation) ? dateEmbauche : creation;
    }
}
