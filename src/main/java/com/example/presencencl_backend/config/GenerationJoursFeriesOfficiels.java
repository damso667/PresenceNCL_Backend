package com.example.presencencl_backend.config;

import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.service.JoursFeriesOfficielsService;
import com.example.presencencl_backend.service.PlateformeEntrepriseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Genere, pour chaque entreprise ACTIVE, les jours feries officiels de son pays pour l'annee en cours (dans son
 * fuseau) et l'annee suivante : au demarrage, puis le 1er de chaque mois (l'annee suivante est donc toujours prete
 * avant le 1er janvier, meme si le serveur ne redemarre pas).
 * <p>
 * Sans effet sur les jours deja presents (l'admin garde la main : un jour desactive ou deplace n'est pas recree).
 * Pays sans calendrier officiel connu : rien n'est genere.
 * <p>
 * Jamais de mode racine : la table entreprise n'est pas filtree, puis chaque generation s'execute dans le contexte
 * de son entreprise ({@link ContexteEntreprise#executerPour}) et dans sa propre transaction ; l'echec d'une entreprise
 * n'empeche pas les suivantes. S'execute apres InitialisationParametres (entreprise historique deja amorcee).
 */
@Slf4j
@Component
@EnableScheduling
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class GenerationJoursFeriesOfficiels implements ApplicationRunner {

    /** Le 1er de chaque mois a 03:00 UTC. */
    static final String PLANIFICATION = "0 0 3 1 * *";

    private final EntrepriseRepository entrepriseRepository;
    private final JoursFeriesOfficielsService joursFeriesOfficielsService;
    private final TransactionTemplate ecriture;
    private final TransactionTemplate lecture;

    public GenerationJoursFeriesOfficiels(EntrepriseRepository entrepriseRepository,
                                          JoursFeriesOfficielsService joursFeriesOfficielsService,
                                          PlatformTransactionManager transactionManager) {
        this.entrepriseRepository = entrepriseRepository;
        this.joursFeriesOfficielsService = joursFeriesOfficielsService;
        this.ecriture = new TransactionTemplate(transactionManager);
        this.lecture = new TransactionTemplate(transactionManager);
        this.lecture.setReadOnly(true);
    }

    /** Pas de @Transactional ici : la session doit s'ouvrir APRES la pose du contexte d'entreprise. */
    @Override
    public void run(ApplicationArguments args) {
        genererPourToutesLesEntreprises();
    }

    @Scheduled(cron = PLANIFICATION, zone = "UTC")
    public void planifiee() {
        genererPourToutesLesEntreprises();
    }

    /** @return nombre de jours crees, toutes entreprises confondues */
    int genererPourToutesLesEntreprises() {
        List<Entreprise> entreprises = Objects.requireNonNull(lecture.execute(statut ->
                entrepriseRepository.findAll().stream()
                        .filter(e -> e.getStatut() == StatutEntreprise.ACTIVE)
                        .toList()));
        int total = 0;
        for (Entreprise entreprise : entreprises) {
            try {
                total += genererPour(entreprise);
            } catch (RuntimeException e) {
                log.error("Génération des jours fériés officiels impossible pour l'entreprise {}",
                        entreprise.getCode(), e);
            }
        }
        return total;
    }

    private int genererPour(Entreprise entreprise) {
        String pays = entreprise.paysOuDefaut();
        if (!JoursFeriesOfficielsService.calendrierDisponible(pays)) {
            return 0;
        }
        int anneeCourante = LocalDate.now(PlateformeEntrepriseService.fuseauEnregistre(entreprise.getFuseauHoraire()))
                .getYear();
        Integer crees = ContexteEntreprise.executerPour(entreprise.getId(), () -> ecriture.execute(statut -> {
            int nombre = 0;
            for (int annee = anneeCourante; annee <= anneeCourante + 1; annee++) {
                GenerationJoursFeriesResponse resultat = joursFeriesOfficielsService.generer(null, annee, pays);
                nombre += resultat.crees().size();
            }
            return nombre;
        }));
        int nombre = crees == null ? 0 : crees;
        if (nombre > 0) {
            log.info("Entreprise {} : {} jour(s) férié(s) officiel(s) créé(s)", entreprise.getCode(), nombre);
        }
        return nombre;
    }
}
