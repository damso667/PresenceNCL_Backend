package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Cree l'entreprise historique (code APP_ENTREPRISE_CODE, defaut NCL) au premier demarrage sur une base vide.
 * Les autres initialisations (horaires, jours feries, admin, borne) s'appliquent ensuite a cette entreprise.
 * <p>
 * Si des entreprises existent deja sans ce code, rien n'est cree (on ne fabrique pas une entreprise par erreur
 * a cause d'une variable d'environnement mal saisie).
 * <p>
 * Tant qu'il n'existe qu'une entreprise, les lignes du journal d'audit ecrites sans entreprise (avant le module 2)
 * lui sont rattachees : elles ne peuvent concerner qu'elle. Operation idempotente, dans la meme transaction.
 * <p>
 * Verrou de transition : tant que le module 2 (code entreprise a la connexion, QR par entreprise) n'existe pas,
 * le demarrage est refuse si la base contient plus d'une entreprise.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5) // apres SynchronisationContraintesEnum, avant InitialisationParametres
@RequiredArgsConstructor
public class InitialisationEntreprise implements ApplicationRunner {

    static final String NOM_PAR_DEFAUT = "PresenceNCL";
    static final String FUSEAU_CAMEROUN = "Africa/Douala";
    static final String MESSAGE_PLUSIEURS_ENTREPRISES = "Plusieurs entreprises détectées : cette version ne gère "
            + "qu'une entreprise ; le module 2 (code entreprise, QR par entreprise) est requis";

    private final EntrepriseRepository entrepriseRepository;
    private final JournalAuditRepository journalAuditRepository;
    private final BootstrapProperties props;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void run(ApplicationArguments args) {
        String code = props.codeEntreprise();
        ContexteEntreprise.enModeRacine(() -> transactionTemplate.execute(statut -> {
            long nombre = entrepriseRepository.count();
            if (nombre > 1) {
                // verrou de transition : sans le module 2, le QR n'est lie a aucune entreprise et un identifiant
                // present dans deux entreprises est ambigu. Demarrer serait dangereux.
                log.error(MESSAGE_PLUSIEURS_ENTREPRISES);
                throw new IllegalStateException(MESSAGE_PLUSIEURS_ENTREPRISES);
            }
            UUID unique;
            if (nombre == 0) {
                Entreprise entreprise = new Entreprise();
                entreprise.setCode(code);
                entreprise.setNom(NOM_PAR_DEFAUT);
                entreprise.setFuseauHoraire(FUSEAU_CAMEROUN);
                entreprise.setToleranceRetardMinutes(0);
                entreprise.setStatut(StatutEntreprise.ACTIVE);
                unique = entrepriseRepository.save(entreprise).getId();
                log.info("Entreprise historique {} créée (fuseau {}, tolérance 0 min)", code, FUSEAU_CAMEROUN);
            } else {
                if (entrepriseRepository.findByCode(code).isEmpty()) {
                    log.warn("Aucune entreprise de code {} : aucune initialisation (horaires, jours fériés, comptes) "
                            + "ne sera faite. Vérifiez APP_ENTREPRISE_CODE", code);
                }
                List<Entreprise> entreprises = entrepriseRepository.findAll();
                unique = entreprises.size() == 1 ? entreprises.get(0).getId() : null;
            }
            rattacherAuditSansEntreprise(unique);
            return null;
        }));
    }

    /** Une seule entreprise : toute ligne d'audit sans entreprise la concerne forcement. */
    private void rattacherAuditSansEntreprise(UUID entrepriseUnique) {
        if (!ContexteEntreprise.estEntrepriseReelle(entrepriseUnique)) {
            return;
        }
        int rattachees = journalAuditRepository.rattacherLignesSansEntreprise(entrepriseUnique);
        if (rattachees > 0) {
            log.info("{} ligne(s) du journal d'audit rattachée(s) à l'entreprise unique", rattachees);
        }
    }
}
