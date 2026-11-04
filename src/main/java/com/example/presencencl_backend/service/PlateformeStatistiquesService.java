package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.plateforme.StatistiquesEntrepriseResponse;
import com.example.presencencl_backend.dto.plateforme.StatistiquesPlateformeResponse;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.Role;
import com.example.presencencl_backend.enumerate.StatutEntreprise;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.enumerate.TypePointage;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.ComptageJour;
import com.example.presencencl_backend.repository.ConvocationRepository;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.JourFerieRepository;
import com.example.presencencl_backend.repository.PointageRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

/**
 * Statistiques de la console plateforme (courbes d'activite). Uniquement des compteurs agreges par jour.
 * <p>
 * Comme {@link PlateformeEntrepriseService} : pas de {@code @Transactional}. Chaque lecture des donnees d'une
 * entreprise pose d'abord son contexte ({@link ContexteEntreprise#executerPour}) puis ouvre une transaction en lecture
 * seule : les requetes JPQL agregees restent filtrees par {@code @TenantId}, jamais en mode racine.
 * <p>
 * <b>Approximation des « attendus »</b> (le calcul exact de {@code PresenceService} est employe par employe et limite
 * a 31 jours) : pour chaque jour, 0 si le jour est ferie (actif) ou de repos ; le nombre d'employes actifs convoques
 * si le jour est « sur convocation » ; sinon le nombre d'employes <i>actuellement</i> actifs dont le suivi a commence
 * (embauche et creation du compte). Les conges et absences justifiees ne sont pas retires, et un employe desactive
 * depuis n'est plus compte sur les jours passes. Le taux est plafonne a 100 %.
 */
@Service
public class PlateformeStatistiquesService {

    public static final int JOURS_MIN = 7;
    public static final int JOURS_MAX = 90;
    public static final int JOURS_PAR_DEFAUT = 30;

    private final EntrepriseRepository entrepriseRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final PointageRepository pointageRepository;
    private final ConvocationRepository convocationRepository;
    private final HoraireJourRepository horaireJourRepository;
    private final JourFerieRepository jourFerieRepository;
    private final TransactionTemplate lecture;

    public PlateformeStatistiquesService(EntrepriseRepository entrepriseRepository,
                                         UtilisateurRepository utilisateurRepository,
                                         PointageRepository pointageRepository,
                                         ConvocationRepository convocationRepository,
                                         HoraireJourRepository horaireJourRepository,
                                         JourFerieRepository jourFerieRepository,
                                         PlatformTransactionManager transactionManager) {
        this.entrepriseRepository = entrepriseRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.pointageRepository = pointageRepository;
        this.convocationRepository = convocationRepository;
        this.horaireJourRepository = horaireJourRepository;
        this.jourFerieRepository = jourFerieRepository;
        this.lecture = new TransactionTemplate(transactionManager);
        this.lecture.setReadOnly(true);
    }

    private record Periode(LocalDate debut, LocalDate fin) {
    }

    private record ActiviteEntreprise(Map<LocalDate, Long> pointages, long employesActifs) {
    }

    // ------------------------------------------------------------------ une entreprise

    public StatistiquesEntrepriseResponse entreprise(UUID entrepriseId, int jours) {
        int duree = validerJours(jours);
        Entreprise entreprise = Objects.requireNonNull(lecture.execute(statut -> entrepriseRepository.findById(entrepriseId)))
                .orElseThrow(() -> new ApiException(CodeErreur.ENTREPRISE_INTROUVABLE));
        ZoneId fuseau = PlateformeEntrepriseService.fuseauEnregistre(entreprise.getFuseauHoraire());
        Periode periode = periode(LocalDate.now(fuseau), duree);
        List<StatistiquesEntrepriseResponse.Jour> lignes = ContexteEntreprise.executerPour(entrepriseId, () ->
                lecture.execute(statut -> calculer(periode, fuseau)));
        return new StatistiquesEntrepriseResponse(entrepriseId, periode.debut(), periode.fin(),
                Objects.requireNonNull(lignes));
    }

    /** Execute dans le contexte de l'entreprise : 5 requetes agregees, quel que soit le nombre de jours. */
    private List<StatistiquesEntrepriseResponse.Jour> calculer(Periode periode, ZoneId fuseau) {
        LocalDate debut = periode.debut();
        LocalDate fin = periode.fin();
        Map<LocalDate, Long> pointages = parJour(pointageRepository.compterParJour(debut, fin));
        Map<LocalDate, Long> presents = parJour(
                pointageRepository.compterComptesParJour(TypePointage.ENTREE, Role.EMPLOYE, debut, fin));
        Map<LocalDate, Long> convoques = parJour(convocationRepository.compterConvoquesParJour(Role.EMPLOYE, debut, fin));
        Set<LocalDate> feries = jourFerieRepository.findByActifTrueAndDateBetweenOrderByDateAsc(debut, fin).stream()
                .map(JourFerie::getDate).collect(Collectors.toSet());
        Map<JourSemaine, TypeJour> types = new EnumMap<>(JourSemaine.class);
        for (HoraireJour horaire : horaireJourRepository.findAll()) {
            types.put(horaire.getJour(), horaire.getTypeJour());
        }
        List<LocalDate> debutsSuivi = utilisateurRepository.debutsSuiviActifs(Role.EMPLOYE).stream()
                .map(d -> d.debut(fuseau)).toList();
        return construireJours(debut, fin, pointages, presents, date -> attendus(
                types.get(JourSemaine.depuis(date.getDayOfWeek())), feries.contains(date),
                convoques.getOrDefault(date, 0L), debutsSuivi, date));
    }

    // ------------------------------------------------------------------ toute la plateforme

    /**
     * Somme des entreprises (une lecture par entreprise dans son contexte : acceptable tant qu'elles sont peu nombreuses).
     * La periode suit le fuseau de la plateforme ; chaque pointage est compte a sa date locale d'entreprise.
     * {@code employesActifs} additionne les employes actifs de toutes les entreprises, suspendues comprises.
     */
    public StatistiquesPlateformeResponse plateforme(int jours) {
        int duree = validerJours(jours);
        Periode periode = periode(LocalDate.now(ZoneId.of(PlateformeEntrepriseService.FUSEAU_PAR_DEFAUT)), duree);
        List<Entreprise> entreprises = Objects.requireNonNull(lecture.execute(statut -> entrepriseRepository.findAll()));
        Map<LocalDate, Long> total = new HashMap<>();
        long employes = 0;
        for (Entreprise entreprise : entreprises) {
            ActiviteEntreprise activite = Objects.requireNonNull(ContexteEntreprise.executerPour(entreprise.getId(), () ->
                    lecture.execute(statut -> new ActiviteEntreprise(
                            parJour(pointageRepository.compterParJour(periode.debut(), periode.fin())),
                            utilisateurRepository.countByRoleAndActifTrue(Role.EMPLOYE)))));
            activite.pointages().forEach((date, nombre) -> total.merge(date, nombre, Long::sum));
            employes += activite.employesActifs();
        }
        List<StatistiquesPlateformeResponse.Jour> lignes = new ArrayList<>();
        for (LocalDate date = periode.debut(); !date.isAfter(periode.fin()); date = date.plusDays(1)) {
            lignes.add(new StatistiquesPlateformeResponse.Jour(date, total.getOrDefault(date, 0L)));
        }
        long actives = entreprises.stream().filter(e -> e.getStatut() == StatutEntreprise.ACTIVE).count();
        long suspendues = entreprises.stream().filter(e -> e.getStatut() == StatutEntreprise.SUSPENDUE).count();
        return new StatistiquesPlateformeResponse(lignes, actives, suspendues, employes);
    }

    // ------------------------------------------------------------------ calculs purs (testes unitairement)

    static int validerJours(int jours) {
        if (jours < JOURS_MIN || jours > JOURS_MAX) {
            throw new ApiException(CodeErreur.VALIDATION,
                    "La période doit compter entre " + JOURS_MIN + " et " + JOURS_MAX + " jours");
        }
        return jours;
    }

    /** Les {@code jours} derniers jours, aujourd'hui inclus. */
    private static Periode periode(LocalDate aujourdhui, int jours) {
        return new Periode(aujourdhui.minusDays(jours - 1L), aujourdhui);
    }

    static Map<LocalDate, Long> parJour(List<ComptageJour> lignes) {
        Map<LocalDate, Long> resultat = new HashMap<>();
        for (ComptageJour ligne : lignes) {
            resultat.merge(ligne.date(), ligne.nombre() == null ? 0L : ligne.nombre(), Long::sum);
        }
        return resultat;
    }

    /** Une ligne par jour de {@code debut} a {@code fin} inclus ; les jours absents des compteurs valent 0. */
    static List<StatistiquesEntrepriseResponse.Jour> construireJours(LocalDate debut, LocalDate fin,
                                                                    Map<LocalDate, Long> pointages,
                                                                    Map<LocalDate, Long> presents,
                                                                    ToLongFunction<LocalDate> attendus) {
        List<StatistiquesEntrepriseResponse.Jour> lignes = new ArrayList<>();
        for (LocalDate date = debut; !date.isAfter(fin); date = date.plusDays(1)) {
            long nbPresents = presents.getOrDefault(date, 0L);
            long nbAttendus = attendus.applyAsLong(date);
            lignes.add(new StatistiquesEntrepriseResponse.Jour(date, pointages.getOrDefault(date, 0L), nbPresents,
                    nbAttendus, taux(nbPresents, nbAttendus)));
        }
        return lignes;
    }

    static long attendus(TypeJour type, boolean ferie, long convoques, List<LocalDate> debutsSuivi, LocalDate date) {
        if (ferie || type == null || type == TypeJour.REPOS) {
            return 0;
        }
        if (type == TypeJour.SUR_CONVOCATION) {
            return convoques;
        }
        return debutsSuivi.stream().filter(debut -> debut == null || !debut.isAfter(date)).count();
    }

    /** Pourcentage arrondi au dixieme, plafonne a 100 ; 0 si personne n'est attendu. */
    static double taux(long presents, long attendus) {
        if (attendus <= 0) {
            return 0.0;
        }
        double pourcentage = Math.round((double) presents / attendus * 1000.0) / 10.0;
        return Math.min(pourcentage, 100.0);
    }
}
