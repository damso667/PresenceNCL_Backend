package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.config.InitialisationParametres;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.plateforme.CreationEntrepriseRequest;
import com.example.presencencl_backend.dto.plateforme.EntrepriseCreeeResponse;
import com.example.presencencl_backend.dto.plateforme.EntreprisePlateformeResponse;
import com.example.presencencl_backend.dto.plateforme.JournalPlateformeResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.JournalAudit;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.PointageRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Gestion des entreprises clientes par le proprietaire de la plateforme.
 * <p>
 * Volontairement SANS {@code @Transactional} sur les methodes publiques : les donnees d'une entreprise ne sont lues
 * ou ecrites qu'apres avoir pose son contexte ({@link ContexteEntreprise#executerPour}, qui refuse une transaction
 * deja ouverte), puis dans une transaction ouverte par {@link TransactionTemplate}. Les compteurs sont donc filtres
 * par {@code @TenantId}, entreprise par entreprise, sans mode racine. La table entreprise, elle, n'est pas filtree.
 */
@Slf4j
@Service
public class PlateformeEntrepriseService {

    public static final String FUSEAU_PAR_DEFAUT = "Africa/Douala";
    public static final String EMAIL_BORNE_PAR_DEFAUT = "borne@presencencl.local";

    private final EntrepriseRepository entrepriseRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final PointageRepository pointageRepository;
    private final HoraireJourRepository horaireJourRepository;
    private final JoursFeriesOfficielsService joursFeriesOfficielsService;
    private final MotDePasseService motDePasseService;
    private final AuditService auditService;
    private final TransactionTemplate ecriture;
    private final TransactionTemplate lecture;

    public PlateformeEntrepriseService(EntrepriseRepository entrepriseRepository,
                                       UtilisateurRepository utilisateurRepository,
                                       PointageRepository pointageRepository,
                                       HoraireJourRepository horaireJourRepository,
                                       JoursFeriesOfficielsService joursFeriesOfficielsService,
                                       MotDePasseService motDePasseService,
                                       AuditService auditService,
                                       PlatformTransactionManager transactionManager) {
        this.entrepriseRepository = entrepriseRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.pointageRepository = pointageRepository;
        this.horaireJourRepository = horaireJourRepository;
        this.joursFeriesOfficielsService = joursFeriesOfficielsService;
        this.motDePasseService = motDePasseService;
        this.auditService = auditService;
        this.ecriture = new TransactionTemplate(transactionManager);
        this.lecture = new TransactionTemplate(transactionManager);
        this.lecture.setReadOnly(true);
    }

    /** Identifiants des comptes crees avec l'entreprise (les mots de passe ne quittent ce service que dans la reponse). */
    private record ComptesInitiaux(UUID adminId, String adminEmail, String adminMotDePasse,
                                   UUID borneId, String borneEmail, String borneMotDePasse) {
    }

    private record Compteurs(Map<Role, Long> utilisateursActifs, Instant derniereActivite, long pointagesMois) {
    }

    private record ChangementStatut(Entreprise entreprise, boolean change) {
    }

    // ------------------------------------------------------------------ creation

    /**
     * Cree l'entreprise en deux temps : (a) la ligne entreprise ACTIVE ; (b) dans le contexte de la nouvelle
     * entreprise, ses horaires, ses jours feries (annee courante et suivante), son admin et sa borne.
     * Si (b) echoue, une transaction de compensation supprime l'entreprise (aucune ligne orpheline), puis l'erreur
     * est relancee.
     */
    public EntrepriseCreeeResponse creer(UUID compteId, CreationEntrepriseRequest requete) {
        String code = requete.codeNormalise();
        ZoneId fuseau = fuseau(requete.fuseauHoraire());
        String saisi = EntrepriseService.validerPays(requete.pays());
        String pays = saisi == null ? Entreprise.PAYS_PAR_DEFAUT : saisi;
        String emailAdmin = normaliserEmail(requete.admin().email());
        String emailBorne = requete.borneEmail() == null || requete.borneEmail().isBlank()
                ? EMAIL_BORNE_PAR_DEFAUT
                : normaliserEmail(requete.borneEmail());
        if (emailAdmin.equals(emailBorne)) {
            throw new ApiException(CodeErreur.EMAIL_DEJA_UTILISE,
                    "L'administrateur et la borne doivent avoir des emails différents");
        }

        UUID entrepriseId = creerLigneEntreprise(code, requete.nom().trim(), fuseau, pays);
        ComptesInitiaux comptes;
        try {
            comptes = ContexteEntreprise.executerPour(entrepriseId, () -> ecriture.execute(statut ->
                    initialiser(fuseau, pays, requete.admin(), emailAdmin, emailBorne)));
        } catch (RuntimeException e) {
            compenser(entrepriseId, e);
            throw e;
        }

        auditService.enregistrer(ActionAudit.ENTREPRISE_CREEE, compteId, entrepriseId,
                "Entreprise " + code + " créée (fuseau " + fuseau.getId() + ", pays " + pays + ")");
        log.info("Entreprise {} créée depuis la console plateforme", code);
        return new EntrepriseCreeeResponse(
                detail(entrepriseId),
                new EntrepriseCreeeResponse.CompteAdmin(comptes.adminId(), comptes.adminEmail(), comptes.adminMotDePasse()),
                new EntrepriseCreeeResponse.CompteBorne(comptes.borneId(), comptes.borneEmail(), comptes.borneMotDePasse()));
    }

    /** (a) Transaction courte : la ligne entreprise seule. Doublon de code : 409. */
    private UUID creerLigneEntreprise(String code, String nom, ZoneId fuseau, String pays) {
        try {
            return ecriture.execute(statut -> {
                if (entrepriseRepository.findByCode(code).isPresent()) {
                    throw new ApiException(CodeErreur.CODE_ENTREPRISE_DEJA_UTILISE);
                }
                Entreprise entreprise = new Entreprise();
                entreprise.setCode(code);
                entreprise.setNom(nom);
                entreprise.setFuseauHoraire(fuseau.getId());
                entreprise.setPays(pays);
                entreprise.setToleranceRetardMinutes(0);
                entreprise.setStatut(StatutEntreprise.ACTIVE);
                return entrepriseRepository.saveAndFlush(entreprise).getId();
            });
        } catch (DataIntegrityViolationException e) {
            // creation simultanee du meme code : l'index unique ux_entreprise_code tranche
            throw new ApiException(CodeErreur.CODE_ENTREPRISE_DEJA_UTILISE);
        }
    }

    /** (b) Execute dans le contexte de la nouvelle entreprise : toutes les lignes recoivent son entreprise_id. */
    private ComptesInitiaux initialiser(ZoneId fuseau, String pays, CreationEntrepriseRequest.AdminInitial adminDemande,
                                        String emailAdmin, String emailBorne) {
        for (JourSemaine jour : JourSemaine.values()) {
            horaireJourRepository.save(InitialisationParametres.horaireParDefaut(jour));
        }
        // pays sans calendrier officiel connu : aucun jour genere, l'admin les saisira
        int anneeCourante = LocalDate.now(fuseau).getYear();
        joursFeriesOfficielsService.generer(null, anneeCourante, pays);
        joursFeriesOfficielsService.generer(null, anneeCourante + 1, pays);

        String motDePasseAdmin = motDePasseService.genererTemporaire();
        Utilisateur admin = new Utilisateur();
        admin.setNom(adminDemande.nom().trim());
        admin.setPrenom(adminDemande.prenom().trim());
        admin.setEmail(emailAdmin);
        admin.setRole(Role.ADMIN);
        admin.setMotDePasse(motDePasseService.hacher(motDePasseAdmin));
        admin.setDoitChangerMdp(true);
        utilisateurRepository.save(admin);
        auditService.enregistrer(ActionAudit.ADMIN_INITIAL_CREE, null, admin.getId(),
                "Créé par la console de la plateforme");

        // compte technique de longue duree : mot de passe plus long que le temporaire de l'admin
        String motDePasseBorne = motDePasseService.genererTemporaire() + motDePasseService.genererTemporaire();
        Utilisateur borne = new Utilisateur();
        borne.setNom("Borne");
        borne.setPrenom("Pointage");
        borne.setEmail(emailBorne);
        borne.setRole(Role.BORNE);
        borne.setMotDePasse(motDePasseService.hacher(motDePasseBorne));
        borne.setDoitChangerMdp(false);
        utilisateurRepository.save(borne);
        auditService.enregistrer(ActionAudit.BORNE_INITIALE_CREEE, null, borne.getId(),
                "Créée par la console de la plateforme");

        return new ComptesInitiaux(admin.getId(), emailAdmin, motDePasseAdmin, borne.getId(), emailBorne, motDePasseBorne);
    }

    /** Supprime l'entreprise dont l'initialisation a echoue (ses donnees ont ete annulees avec la transaction (b)). */
    private void compenser(UUID entrepriseId, RuntimeException cause) {
        try {
            ecriture.executeWithoutResult(statut -> entrepriseRepository.deleteById(entrepriseId));
            log.warn("Création d'entreprise annulée : initialisation impossible ({})", cause.getClass().getSimpleName());
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
            log.error("Compensation impossible : l'entreprise {} reste sans données initiales", entrepriseId, e);
        }
    }

    // ------------------------------------------------------------------ consultation

    public List<EntreprisePlateformeResponse> lister() {
        List<Entreprise> entreprises = lecture.execute(statut ->
                entrepriseRepository.findAll(Sort.by(Sort.Direction.ASC, "creeLe")));
        return Objects.requireNonNull(entreprises).stream().map(this::vue).toList();
    }

    public EntreprisePlateformeResponse detail(UUID entrepriseId) {
        return vue(charger(entrepriseId));
    }

    public PageResponse<JournalPlateformeResponse> journal(int page, int taille) {
        Page<JournalAudit> lignes = auditService.journalPlateforme(page, taille);
        Set<UUID> cibles = lignes.getContent().stream().map(JournalAudit::getCibleId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> codes = cibles.isEmpty() ? Map.of() : Objects.requireNonNull(lecture.execute(statut ->
                entrepriseRepository.findAllById(cibles).stream()
                        .collect(Collectors.toMap(Entreprise::getId, Entreprise::getCode))));
        return PageResponse.depuis(lignes, l -> new JournalPlateformeResponse(l.getHorodatage(), l.getAction(),
                l.getCibleId() == null ? null : codes.get(l.getCibleId()), l.getDetails(), l.getAdresseIp()));
    }

    // ------------------------------------------------------------------ suspension

    public EntreprisePlateformeResponse suspendre(UUID compteId, UUID entrepriseId, String motif) {
        return changerStatut(compteId, entrepriseId, StatutEntreprise.SUSPENDUE, ActionAudit.ENTREPRISE_SUSPENDUE, motif);
    }

    public EntreprisePlateformeResponse reactiver(UUID compteId, UUID entrepriseId, String motif) {
        return changerStatut(compteId, entrepriseId, StatutEntreprise.ACTIVE, ActionAudit.ENTREPRISE_REACTIVEE, motif);
    }

    /** Idempotent : une entreprise deja dans le statut demande n'est pas modifiee et rien n'est journalise. */
    private EntreprisePlateformeResponse changerStatut(UUID compteId, UUID entrepriseId, StatutEntreprise cible,
                                                      ActionAudit action, String motif) {
        ChangementStatut resultat = Objects.requireNonNull(ecriture.execute(statut -> {
            Entreprise entreprise = entrepriseRepository.findById(entrepriseId)
                    .orElseThrow(() -> new ApiException(CodeErreur.ENTREPRISE_INTROUVABLE));
            if (entreprise.getStatut() == cible) {
                return new ChangementStatut(entreprise, false);
            }
            entreprise.setStatut(cible);
            String details = "Entreprise " + entreprise.getCode()
                    + (motif == null || motif.isBlank() ? "" : " — motif : " + motif.trim());
            // contexte ferme : ligne de journal sans entreprise (journal de la plateforme), cible = l'entreprise
            auditService.enregistrer(action, compteId, entrepriseId, details);
            return new ChangementStatut(entreprise, true);
        }));
        if (resultat.change()) {
            log.info("Entreprise {} : statut {}", resultat.entreprise().getCode(), cible);
        }
        return vue(resultat.entreprise());
    }

    // ------------------------------------------------------------------ interne

    private Entreprise charger(UUID entrepriseId) {
        return Objects.requireNonNull(lecture.execute(statut -> entrepriseRepository.findById(entrepriseId)))
                .orElseThrow(() -> new ApiException(CodeErreur.ENTREPRISE_INTROUVABLE));
    }

    /** Compteurs lus DANS le contexte de l'entreprise (filtre @TenantId), jamais en mode racine. */
    private EntreprisePlateformeResponse vue(Entreprise entreprise) {
        ZoneId fuseau = fuseauEnregistre(entreprise.getFuseauHoraire());
        Compteurs compteurs = ContexteEntreprise.executerPour(entreprise.getId(), () -> lecture.execute(statut -> {
            Map<Role, Long> actifs = new EnumMap<>(Role.class);
            for (Role role : Role.values()) {
                actifs.put(role, utilisateurRepository.countByRoleAndActifTrue(role));
            }
            LocalDate aujourdhui = LocalDate.now(fuseau);
            long pointagesMois = pointageRepository.countByDateLocaleBetween(
                    aujourdhui.withDayOfMonth(1), aujourdhui.with(TemporalAdjusters.lastDayOfMonth()));
            Instant derniere = Stream.of(pointageRepository.dernierHorodatage(), utilisateurRepository.derniereConnexion())
                    .flatMap(Optional::stream)
                    .max(Instant::compareTo)
                    .orElse(null);
            return new Compteurs(actifs, derniere, pointagesMois);
        }));
        Objects.requireNonNull(compteurs);
        return new EntreprisePlateformeResponse(entreprise.getId(), entreprise.getCode(), entreprise.getNom(),
                entreprise.getFuseauHoraire(), entreprise.paysOuDefaut(), entreprise.getStatut(), entreprise.getCreeLe(),
                compteurs.utilisateursActifs(), compteurs.derniereActivite(), compteurs.pointagesMois());
    }

    /** Fuseau saisi a la creation : defaut Africa/Douala, sinon un identifiant IANA valide (400 sinon). */
    static ZoneId fuseau(String saisi) {
        if (saisi == null || saisi.isBlank()) {
            return ZoneId.of(FUSEAU_PAR_DEFAUT);
        }
        try {
            return ZoneId.of(saisi.trim());
        } catch (DateTimeException e) {
            throw new ApiException(CodeErreur.FUSEAU_HORAIRE_INVALIDE);
        }
    }

    /** Fuseau enregistre en base, ou Africa/Douala s'il est absent ou devenu inconnu (jamais d'exception). */
    public static ZoneId fuseauEnregistre(String fuseau) {
        try {
            return ZoneId.of(fuseau);
        } catch (DateTimeException | NullPointerException e) {
            return ZoneId.of(FUSEAU_PAR_DEFAUT);
        }
    }

    private static String normaliserEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
