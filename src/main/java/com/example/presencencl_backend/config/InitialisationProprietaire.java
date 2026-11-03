package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.ComptePlateforme;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.repository.ComptePlateformeRepository;
import com.example.presencencl_backend.service.AuditService;
import com.example.presencencl_backend.service.MotDePasseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Cree le compte du proprietaire de la plateforme au demarrage, UNIQUEMENT si aucun compte plateforme n'existe
 * (APP_PROPRIETAIRE_EMAIL / APP_PROPRIETAIRE_MOT_DE_PASSE). Un compte existant n'est jamais modifie.
 * <p>
 * Variables absentes ou mot de passe trop court : simple avertissement, le demarrage continue (les entreprises
 * fonctionnent sans console). Le mot de passe n'est jamais journalise.
 * Execute apres SynchronisationContraintesEnum (l'action d'audit PLATEFORME_COMPTE_CREE doit etre autorisee en base).
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
@RequiredArgsConstructor
public class InitialisationProprietaire implements ApplicationRunner {

    public static final int LONGUEUR_MIN_MOT_DE_PASSE = 16;

    private final BootstrapProperties props;
    private final ComptePlateformeRepository comptePlateformeRepository;
    private final MotDePasseService motDePasseService;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void run(ApplicationArguments args) {
        // contexte d'entreprise ferme : la table compte_plateforme n'est pas filtree, l'audit est sans entreprise
        transactionTemplate.executeWithoutResult(statut -> creerSiAbsent());
    }

    void creerSiAbsent() {
        if (comptePlateformeRepository.count() > 0) {
            return;
        }
        String email = props.proprietaireEmail();
        String motDePasse = props.proprietaireMotDePasse();
        if (estVide(email) || estVide(motDePasse)) {
            log.warn("Aucun compte propriétaire de la plateforme : définissez APP_PROPRIETAIRE_EMAIL et "
                    + "APP_PROPRIETAIRE_MOT_DE_PASSE pour en créer un");
            return;
        }
        if (motDePasse.length() < LONGUEUR_MIN_MOT_DE_PASSE) {
            log.warn("Compte propriétaire non créé : APP_PROPRIETAIRE_MOT_DE_PASSE doit contenir au moins {} caractères",
                    LONGUEUR_MIN_MOT_DE_PASSE);
            return;
        }
        if (motDePasse.getBytes(StandardCharsets.UTF_8).length > MotDePasseService.OCTETS_MAX) {
            log.warn("Compte propriétaire non créé : APP_PROPRIETAIRE_MOT_DE_PASSE dépasse {} octets",
                    MotDePasseService.OCTETS_MAX);
            return;
        }

        ComptePlateforme compte = new ComptePlateforme();
        compte.setEmail(email.trim().toLowerCase(Locale.ROOT));
        compte.setMotDePasse(motDePasseService.hacher(motDePasse));
        compte.setActif(true);
        comptePlateformeRepository.save(compte);
        auditService.enregistrer(ActionAudit.PLATEFORME_COMPTE_CREE, null, compte.getId(), "Compte initial");
        log.info("Compte propriétaire de la plateforme créé");
    }

    private static boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
