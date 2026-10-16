package com.example.presencencl_backend.config;

import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import com.example.presencencl_backend.service.AuditService;
import com.example.presencencl_backend.service.MotDePasseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Cree le premier administrateur au demarrage si aucun n'existe (APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD).
 * Une fois un admin present, ces variables sont ignorees.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InitialisationAdmin implements ApplicationRunner {

    private final BootstrapProperties props;
    private final UtilisateurRepository utilisateurRepository;
    private final MotDePasseService motDePasseService;
    private final AuditService auditService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (utilisateurRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        if (estVide(props.adminEmail()) || estVide(props.adminMotDePasse())) {
            log.warn("Aucun administrateur en base : définissez APP_ADMIN_EMAIL et APP_ADMIN_PASSWORD pour en créer un");
            return;
        }

        Utilisateur admin = new Utilisateur();
        admin.setNom("Administrateur");
        admin.setPrenom("Principal");
        admin.setEmail(props.adminEmail().trim().toLowerCase(Locale.ROOT));
        admin.setRole(Role.ADMIN);
        admin.setMotDePasse(motDePasseService.hacher(props.adminMotDePasse()));
        admin.setDoitChangerMdp(true);
        utilisateurRepository.save(admin);

        auditService.enregistrer(ActionAudit.ADMIN_INITIAL_CREE, null, admin.getId(), null);
        log.info("Administrateur initial créé ({}). Changement de mot de passe exigé à la première connexion",
                admin.getEmail());
    }

    private static boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
