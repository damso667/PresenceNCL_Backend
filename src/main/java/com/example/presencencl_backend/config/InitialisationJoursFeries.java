package com.example.presencencl_backend.config;

import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.service.EntrepriseService;
import com.example.presencencl_backend.service.JoursFeriesCamerounService;
import com.example.presencencl_backend.service.ParametresService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Au demarrage : genere, pour l'entreprise historique, les jours feries officiels du Cameroun de l'annee en cours
 * et de l'annee suivante.
 * Sans effet sur les jours deja presents (l'admin garde la main : un jour desactive ou deplace n'est pas recree).
 * S'execute apres InitialisationParametres (il a besoin du fuseau horaire pour connaitre l'annee en cours).
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class InitialisationJoursFeries implements ApplicationRunner {

    private final EntrepriseService entrepriseService;
    private final JoursFeriesCamerounService joursFeriesCamerounService;
    private final ParametresService parametresService;
    private final TransactionTemplate transactionTemplate;

    /** Pas de @Transactional ici : la session doit s'ouvrir APRES la pose du contexte d'entreprise. */
    @Override
    public void run(ApplicationArguments args) {
        Optional<Entreprise> entreprise = entrepriseService.historique();
        if (entreprise.isEmpty()) {
            return;
        }
        ContexteEntreprise.executerPour(entreprise.get().getId(), () -> transactionTemplate.execute(statut -> {
            int anneeCourante = parametresService.maintenant().getYear();
            for (int annee = anneeCourante; annee <= anneeCourante + 1; annee++) {
                GenerationJoursFeriesResponse resultat = joursFeriesCamerounService.generer(null, annee);
                if (!resultat.crees().isEmpty()) {
                    log.info("Jours fériés officiels {} créés : {}", annee, resultat.crees().size());
                }
            }
            return null;
        }));
    }
}
