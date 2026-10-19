package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.entity.ParametresEntreprise;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.ParametresEntrepriseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

/**
 * Cree les parametres et les horaires par defaut au premier demarrage.
 * Ne modifie jamais une valeur deja en base : les changements de l'admin sont conserves.
 * <pre>
 *  Lundi -> vendredi : TRAVAILLE        08:30 - 18:30, pause 12:30 - 14:30, arrivee refusee apres 14:30
 *  Samedi            : SUR_CONVOCATION  08:30 - 13:30, sans pause
 *  Dimanche          : REPOS
 * </pre>
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10) // juste apres SynchronisationContraintesEnum, avant InitialisationJoursFeries
@RequiredArgsConstructor
public class InitialisationParametres implements ApplicationRunner {

    private static final String FUSEAU_CAMEROUN = "Africa/Douala";

    private final ParametresEntrepriseRepository parametresRepository;
    private final HoraireJourRepository horaireJourRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!parametresRepository.existsById(ParametresEntreprise.ID_UNIQUE)) {
            ParametresEntreprise p = new ParametresEntreprise();
            p.setId(ParametresEntreprise.ID_UNIQUE);
            p.setFuseauHoraire(FUSEAU_CAMEROUN);
            p.setToleranceRetardMinutes(0);
            parametresRepository.save(p);
            log.info("Paramètres de l'entreprise initialisés (fuseau {}, tolérance 0 min)", FUSEAU_CAMEROUN);
        }

        for (JourSemaine jour : JourSemaine.values()) {
            if (!horaireJourRepository.existsById(jour)) {
                horaireJourRepository.save(horaireParDefaut(jour));
                log.info("Horaire par défaut créé pour {}", jour);
            }
        }
    }

    private static HoraireJour horaireParDefaut(JourSemaine jour) {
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
