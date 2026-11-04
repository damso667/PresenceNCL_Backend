package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.service.EntrepriseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalTime;
import java.util.Optional;

/**
 * Cree les horaires par defaut de l'entreprise historique au premier demarrage
 * (ses parametres generaux sont crees avec elle par InitialisationEntreprise).
 * Ne modifie jamais une valeur deja en base : les changements de l'admin sont conserves.
 * <pre>
 *  Lundi -> vendredi : TRAVAILLE        08:30 - 18:30, pause 12:30 - 14:30, arrivee refusee apres 14:30
 *  Samedi            : SUR_CONVOCATION  08:30 - 13:30, sans pause
 *  Dimanche          : REPOS
 * </pre>
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10) // apres InitialisationEntreprise, avant GenerationJoursFeriesOfficiels
@RequiredArgsConstructor
public class InitialisationParametres implements ApplicationRunner {

    private final EntrepriseService entrepriseService;
    private final HoraireJourRepository horaireJourRepository;
    private final TransactionTemplate transactionTemplate;

    /** Pas de @Transactional ici : la session doit s'ouvrir APRES la pose du contexte d'entreprise. */
    @Override
    public void run(ApplicationArguments args) {
        Optional<Entreprise> entreprise = entrepriseService.historique();
        if (entreprise.isEmpty()) {
            return;
        }
        ContexteEntreprise.executerPour(entreprise.get().getId(), () -> transactionTemplate.execute(statut -> {
            for (JourSemaine jour : JourSemaine.values()) {
                if (!horaireJourRepository.existsByJour(jour)) {
                    horaireJourRepository.save(horaireParDefaut(jour));
                    log.info("Horaire par défaut créé pour {}", jour);
                }
            }
            return null;
        }));
    }

    /** Horaires par defaut d'une nouvelle entreprise (reutilisables par la creation d'entreprise du module 3). */
    public static HoraireJour horaireParDefaut(JourSemaine jour) {
        return switch (jour) {
            case SAMEDI -> {
                HoraireJour h = new HoraireJour(jour, TypeJour.SUR_CONVOCATION);
                h.setHeureDebut(LocalTime.of(8, 30));
                h.setHeureFin(LocalTime.of(13, 30));
                yield h;
            }
            case DIMANCHE -> new HoraireJour(jour, TypeJour.REPOS);
            default -> {
                HoraireJour h = new HoraireJour(jour, TypeJour.TRAVAILLE);
                h.setHeureDebut(LocalTime.of(8, 30));
                h.setHeureFin(LocalTime.of(18, 30));
                h.setPauseDebut(LocalTime.of(12, 30));
                h.setPauseFin(LocalTime.of(14, 30));
                h.setHeureLimiteArrivee(LocalTime.of(14, 30));
                yield h;
            }
        };
    }
}
