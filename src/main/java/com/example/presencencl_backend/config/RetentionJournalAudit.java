package com.example.presencencl_backend.config;

import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

/**
 * Rétention du journal d'audit : chaque jour à 02:30 UTC, supprime
 * <ul>
 *     <li>les lignes {@code QR_BORNE_EMIS} de plus de {@value #JOURS_QR} jours (émission de QR, plus journalisée) ;</li>
 *     <li>toutes les lignes plus anciennes que {@code app.journal.retention-jours} (365 par défaut).</li>
 * </ul>
 * Purge GLOBALE (toutes entreprises et lignes sans entreprise) : la table journal_audit n'est pas cloisonnée par
 * Hibernate et la durée de conservation est la même pour tous. Seule classe autorisée à appeler les méthodes de purge
 * du dépôt (liste blanche d'ArchitectureMultiEntrepriseTest).
 * <p>
 * Par lots de {@value #TAILLE_LOT} lignes, chacun dans sa propre transaction courte (la table n'est jamais verrouillée
 * longtemps), au plus {@value #MAX_LOTS} lots par passage (le reste part au passage suivant). Seul un log applicatif
 * est écrit (aucune ligne d'audit). Une erreur est journalisée et n'empêche pas le passage suivant.
 */
@Slf4j
@Component
@EnableScheduling
public class RetentionJournalAudit {

    /** Tous les jours à 02:30 UTC. */
    static final String PLANIFICATION = "0 30 2 * * *";
    static final int TAILLE_LOT = 1000;
    static final int MAX_LOTS = 500;
    static final int JOURS_QR = 7;

    private final JournalAuditRepository journalAuditRepository;
    private final int retentionJours;
    private final Clock horloge;

    @Autowired
    public RetentionJournalAudit(JournalAuditRepository journalAuditRepository,
                                 @Value("${app.journal.retention-jours:365}") int retentionJours) {
        this(journalAuditRepository, retentionJours, Clock.systemUTC());
    }

    /** Pour les tests : horloge imposée. */
    RetentionJournalAudit(JournalAuditRepository journalAuditRepository, int retentionJours, Clock horloge) {
        if (retentionJours < 1) {
            throw new IllegalArgumentException("app.journal.retention-jours doit être supérieur ou égal à 1");
        }
        this.journalAuditRepository = journalAuditRepository;
        this.retentionJours = retentionJours;
        this.horloge = horloge;
    }

    @Scheduled(cron = PLANIFICATION, zone = "UTC")
    public void planifiee() {
        purger();
    }

    /** @return nombre de lignes supprimées pendant ce passage */
    long purger() {
        Instant maintenant = horloge.instant();
        Instant seuilQr = maintenant.minus(Duration.ofDays(JOURS_QR));
        Instant seuilGeneral = maintenant.minus(Duration.ofDays(retentionJours));
        Pageable lot = PageRequest.of(0, TAILLE_LOT);

        long qr = supprimerParLots("QR_BORNE_EMIS",
                () -> journalAuditRepository.idsPurgeActionAnterieursA(ActionAudit.QR_BORNE_EMIS, seuilQr, lot));
        long anciennes = supprimerParLots("rétention " + retentionJours + " jours",
                () -> journalAuditRepository.idsPurgeAnterieursA(seuilGeneral, lot));
        log.info("Rétention du journal d'audit : {} ligne(s) supprimée(s) ({} QR_BORNE_EMIS de plus de {} jours, "
                + "{} de plus de {} jours)", qr + anciennes, qr, JOURS_QR, anciennes, retentionJours);
        return qr + anciennes;
    }

    private long supprimerParLots(String libelle, Supplier<List<Long>> prochainLot) {
        long total = 0;
        try {
            for (int numero = 0; numero < MAX_LOTS; numero++) {
                List<Long> ids = prochainLot.get();
                if (ids.isEmpty()) {
                    break;
                }
                int supprimees = journalAuditRepository.supprimerPurgeParIds(ids);
                total += supprimees;
                if (ids.size() < TAILLE_LOT || supprimees == 0) {
                    break;
                }
            }
        } catch (RuntimeException e) {
            log.error("Rétention du journal d'audit ({}) interrompue après {} ligne(s) supprimée(s)", libelle, total, e);
        }
        return total;
    }
}
