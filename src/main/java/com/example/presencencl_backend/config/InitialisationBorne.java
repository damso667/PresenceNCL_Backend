package com.example.presencencl_backend.config;

import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.AuditService;
import com.example.presencencl_backend.service.EntrepriseService;
import com.example.presencencl_backend.service.MotDePasseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.Locale;
import java.util.Optional;

@Slf4j @Component @RequiredArgsConstructor @Order(Ordered.LOWEST_PRECEDENCE)
/**
 * Configuration Spring dédiée à InitialisationBorne : compte borne de l'entreprise historique.
 */
public class InitialisationBorne implements ApplicationRunner {
    private final BootstrapProperties props;
    private final UtilisateurRepository utilisateurs;
    private final MotDePasseService motsDePasse;
    private final AuditService audit;
    private final EntrepriseService entrepriseService;
    private final TransactionTemplate transactionTemplate;

    /** Pas de @Transactional ici : la session doit s'ouvrir APRES la pose du contexte d'entreprise. */
    @Override
    public void run(ApplicationArguments args) {
        Optional<Entreprise> entreprise = entrepriseService.historique();
        if (entreprise.isEmpty()) return;
        ContexteEntreprise.executerPour(entreprise.get().getId(), () -> transactionTemplate.execute(statut -> {
            creerSiAbsente();
            return null;
        }));
    }

    private void creerSiAbsente() {
        if (utilisateurs.existsByRole(Role.BORNE)) return;
        if (props.borneEmail() == null || props.borneEmail().isBlank()
                || props.borneMotDePasse() == null || props.borneMotDePasse().isBlank()) {
            log.warn("Borne QR non initialisée : renseignez APP_BORNE_EMAIL et APP_BORNE_PASSWORD");
            return;
        }
        String email = props.borneEmail().trim().toLowerCase(Locale.ROOT);
        if (utilisateurs.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("APP_BORNE_EMAIL est déjà associé à un autre compte");
        }
        Utilisateur borne = new Utilisateur();
        borne.setNom("Borne"); borne.setPrenom("Pointage"); borne.setEmail(email);
        borne.setRole(Role.BORNE); borne.setMotDePasse(motsDePasse.hacher(props.borneMotDePasse()));
        borne.setDoitChangerMdp(false);
        utilisateurs.save(borne);
        audit.enregistrer(ActionAudit.BORNE_INITIALE_CREEE, null, borne.getId(), "Compte borne configuré");
        log.info("Compte borne QR initialisé ({})", email);
    }
}
