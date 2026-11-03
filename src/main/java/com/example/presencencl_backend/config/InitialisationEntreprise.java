package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cree l'entreprise historique (code APP_ENTREPRISE_CODE, defaut NCL) au premier demarrage sur une base vide.
 * Les autres initialisations (horaires, jours feries, admin, borne) s'appliquent ensuite a cette entreprise.
 * <p>
 * Si des entreprises existent deja sans ce code, rien n'est cree (on ne fabrique pas une entreprise par erreur
 * a cause d'une variable d'environnement mal saisie).
 * <p>
 * Plusieurs entreprises sont autorisees depuis le module 2 (code entreprise a la connexion, entreprise dans le
 * jeton, QR lie a l'entreprise, limitation des connexions).
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5) // apres SynchronisationContraintesEnum, avant InitialisationParametres
@RequiredArgsConstructor
public class InitialisationEntreprise implements ApplicationRunner {

    static final String NOM_PAR_DEFAUT = "PresenceNCL";
    static final String FUSEAU_CAMEROUN = "Africa/Douala";

    private final EntrepriseRepository entrepriseRepository;
    private final BootstrapProperties props;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void run(ApplicationArguments args) {
        String code = props.codeEntreprise();
        ContexteEntreprise.enModeRacine(() -> transactionTemplate.execute(statut -> {
            if (entrepriseRepository.count() == 0) {
                Entreprise entreprise = new Entreprise();
                entreprise.setCode(code);
                entreprise.setNom(NOM_PAR_DEFAUT);
                entreprise.setFuseauHoraire(FUSEAU_CAMEROUN);
                entreprise.setToleranceRetardMinutes(0);
                entreprise.setStatut(StatutEntreprise.ACTIVE);
                entrepriseRepository.save(entreprise);
                log.info("Entreprise historique {} créée (fuseau {}, tolérance 0 min)", code, FUSEAU_CAMEROUN);
            } else if (entrepriseRepository.findByCode(code).isEmpty()) {
                log.warn("Aucune entreprise de code {} : aucune initialisation (horaires, jours fériés, comptes) "
                        + "ne sera faite. Vérifiez APP_ENTREPRISE_CODE", code);
            }
            return null;
        }));
    }
}
