package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.presence.*;
import com.example.presencencl_backend.dto.parametres.EvaluationHoraire;
import com.example.presencencl_backend.entity.*;
import com.example.presencencl_backend.enumerate.*;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/** Calcul des synthèses quotidiennes et corrections administratives historisées. */
@Service @RequiredArgsConstructor
public class PresenceService {
    private final UtilisateurRepository utilisateurs;
    private final PointageRepository pointages;
    private final CorrectionPointageRepository corrections;
    private final PeriodeAbsenceRepository periodesAbsence;
    private final JourFerieRepository joursFeries;
    private final ConvocationRepository convocations;
    private final HoraireJourRepository horaires;
    private final ParametresService parametres;
    private final RegleHoraireService reglesHoraires;
    private final AuditService audit;

    @Transactional(readOnly=true)
    /** Calcule la synthèse journalière des employés pour l’administration, avec filtre de statut facultatif.
     * @param date jour local; la date courante est utilisée si elle est absente
     * @param filtre statut de présence à retenir, ou {@code null} pour tout afficher
     * @return synthèses calculées à partir des pointages, horaires et absences connues
     */
    public List<PresenceJourResponse> calculerPourAdmin(LocalDate date, StatutPresenceJournee filtre) {
        LocalDate jour = date == null ? parametres.maintenant().toLocalDate() : date;
        return calculerPourAdmin(jour, jour, null, filtre, true);
    }

    @Transactional(readOnly=true)
    /** Produit les synthèses d’une période pour alimenter un rapport exportable.
     * @param debut premier jour inclus
     * @param fin dernier jour inclus
     * @param utilisateurId limite facultative à un employé
     * @param filtre limite facultative à un statut de présence
     * @return lignes de rapport calculées pour la période
     */
    public List<PresenceJourResponse> rapportPourAdmin(LocalDate debut, LocalDate fin, UUID utilisateurId,
                                                         StatutPresenceJournee filtre) {
        return calculerPourAdmin(debut, fin, utilisateurId, filtre, false);
    }

    private List<PresenceJourResponse> calculerPourAdmin(LocalDate debut, LocalDate fin, UUID utilisateurId,
                                                           StatutPresenceJournee filtre, boolean actifsSeulement) {
        if (debut == null || fin == null || debut.isAfter(fin)
                || java.time.temporal.ChronoUnit.DAYS.between(debut, fin) > 30)
            throw new ApiException(CodeErreur.PERIODE_INVALIDE,
                    "La période du rapport doit être valide et ne pas dépasser 31 jours");
        List<Utilisateur> equipe = actifsSeulement
                ? utilisateurs.findByRoleAndActifTrueOrderByNomAscPrenomAsc(Role.EMPLOYE)
                : utilisateurs.findByRoleOrderByNomAscPrenomAsc(Role.EMPLOYE);
        if (utilisateurId != null) equipe = equipe.stream().filter(u -> u.getId().equals(utilisateurId)).toList();
        if (utilisateurId != null && equipe.isEmpty())
            throw new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE);

        var maintenant = parametres.maintenant();
        Map<JourEmploye, List<Pointage>> pointagesParJour = grouper(pointages.findByDateLocaleBetweenOrderByDateLocaleAscHorodatageAsc(debut, fin),
                p -> new JourEmploye(p.getUtilisateur().getId(), p.getDateLocale()));
        Map<JourEmploye, List<CorrectionPointage>> correctionsParJour = grouper(
                corrections.findByDateLocaleBetweenOrderByDateLocaleAscCreeLeAsc(debut, fin),
                c -> new JourEmploye(c.getUtilisateur().getId(), c.getDateLocale()));
        Map<JourEmploye, List<PeriodeAbsence>> absencesParJour = new HashMap<>();
        for (PeriodeAbsence p : periodesAbsence.approuveesDansPlage(debut, fin, StatutPeriodeAbsence.APPROUVEE)) {
            LocalDate d = p.getDateDebut().isBefore(debut) ? debut : p.getDateDebut();
            LocalDate stop = p.getDateFin().isAfter(fin) ? fin : p.getDateFin();
            while (!d.isAfter(stop)) {
                absencesParJour.computeIfAbsent(new JourEmploye(p.getUtilisateur().getId(), d), ignored -> new ArrayList<>()).add(p);
                d = d.plusDays(1);
            }
        }
        Map<LocalDate, JourFerie> feriesParJour = new HashMap<>();
        joursFeries.findByActifTrueAndDateBetweenOrderByDateAsc(debut, fin).forEach(j -> feriesParJour.put(j.getDate(), j));
        Set<JourEmploye> convocationsActives = new HashSet<>();
        convocations.findByDateTravailBetweenAndActiveTrue(debut, fin).forEach(c ->
                convocationsActives.add(new JourEmploye(c.getUtilisateur().getId(), c.getDateTravail())));
        Map<JourSemaine, HoraireJour> horaireParJour = new EnumMap<>(JourSemaine.class);
        horaires.findAll().forEach(h -> horaireParJour.put(h.getJour(), h));

        List<PresenceJourResponse> resultat = new ArrayList<>();
        for (LocalDate d = debut; !d.isAfter(fin); d = d.plusDays(1)) {
            HoraireJour h = horaireParJour.get(JourSemaine.depuis(d.getDayOfWeek()));
            for (Utilisateur u : equipe) {
                JourEmploye cle = new JourEmploye(u.getId(), d);
                PresenceJourResponse presence = calculer(u, d, maintenant, h,
                        pointagesParJour.getOrDefault(cle, List.of()), correctionsParJour.getOrDefault(cle, List.of()),
                        feriesParJour.get(d), absencesParJour.getOrDefault(cle, List.of()), convocationsActives.contains(cle));
                if (filtre == null || presence.statut() == filtre) resultat.add(presence);
            }
        }
        return resultat;
    }

    @Transactional(readOnly=true)
    public PresenceJourResponse calculerPourEmploye(UUID utilisateurId, LocalDate date) {
        LocalDate jour = date == null ? parametres.maintenant().toLocalDate() : date;
        Utilisateur u = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        HoraireJour h = parametres.horaire(JourSemaine.depuis(jour.getDayOfWeek()));
        return calculer(u, jour, parametres.maintenant(), h,
                pointages.findByUtilisateurIdAndDateLocaleOrderByHorodatageAsc(utilisateurId, jour),
                corrections.findByUtilisateurIdAndDateLocaleOrderByCreeLeAsc(utilisateurId, jour),
                joursFeries.findByDateAndActifTrue(jour).orElse(null),
                periodesAbsence.pourUtilisateurEtDate(utilisateurId, jour, StatutPeriodeAbsence.APPROUVEE),
                horaireAttendu(h, convocations.existsByUtilisateurIdAndDateTravailAndActiveTrue(utilisateurId, jour)));
    }

    @Transactional
    /** Ajoute une correction administrative historisée sans effacer le pointage d’origine.
     * @param adminId administrateur à l’origine de la modification
     * @param utilisateurId employé concerné
     * @param date jour corrigé
     * @param requete données corrigées et motif
     * @return correction créée
     */
    public CorrectionPointageResponse corriger(UUID adminId, UUID utilisateurId, LocalDate date,
                                                 CorrectionPointageRequest request) {
        if (request.motif() == null || request.motif().isBlank())
            throw new ApiException(CodeErreur.CORRECTION_MOTIF_REQUIS);
        if (date.isAfter(parametres.maintenant().toLocalDate()))
            throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE, "Impossible de corriger une date future");
        var maintenant = parametres.maintenant();
        if (date.equals(maintenant.toLocalDate()) && request.heure().isAfter(maintenant.toLocalTime()))
            throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                    "L'heure corrigée ne peut pas être dans le futur");
        Utilisateur u = utilisateurs.verrouillerParId(utilisateurId)
                .filter(e -> e.getRole() == Role.EMPLOYE)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));

        if (request.pointageId() != null && request.correctionId() != null)
            throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                    "Ciblez soit un pointage d'origine, soit une correction précédente");
        Pointage cible = null;
        CorrectionPointage correctionCible = null;
        if (request.correctionId() != null) {
            correctionCible = corrections.findByIdAndUtilisateurIdAndDateLocale(request.correctionId(), utilisateurId, date)
                    .orElseThrow(() -> new ApiException(CodeErreur.CORRECTION_POINTAGE_INTROUVABLE));
            if (correctionCible.getType() != request.type())
                throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                        "Le type de correction doit correspondre au pointage corrigé");
        } else if (request.pointageId() != null) {
            cible = pointages.findByIdAndUtilisateurIdAndDateLocale(request.pointageId(), utilisateurId, date)
                    .orElseThrow(() -> new ApiException(CodeErreur.CORRECTION_POINTAGE_INTROUVABLE));
            if (cible.getType() != request.type())
                throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                        "Le type de correction doit correspondre au pointage ciblé");
        } else if (pointages.findByUtilisateurIdAndDateLocaleOrderByHorodatageAsc(utilisateurId, date)
                .stream().anyMatch(p -> p.getType() == request.type())) {
            throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                    "Un pointage de ce type existe déjà : fournissez son identifiant pour corriger son heure");
        }

        List<Pointage> bruts = pointages.findByUtilisateurIdAndDateLocaleOrderByHorodatageAsc(utilisateurId, date);
        List<CorrectionPointage> existantes = corrections.findByUtilisateurIdAndDateLocaleOrderByCreeLeAsc(utilisateurId, date);
        List<Evenement> effectifs = evenements(bruts, existantes);
        UUID cibleId = correctionCible != null ? correctionCible.getId() : (cible == null ? null : cible.getId());
        boolean cibleEstCorrection = correctionCible != null;
        Evenement evenementCible = cibleId == null ? null : effectifs.stream()
                .filter(e -> cibleId.equals(e.pointageId)).findFirst().orElse(null);
        if (cibleEstCorrection && evenementCible == null)
            throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                    "Cette correction a déjà été remplacée; ciblez la correction actuellement appliquée");
        LocalTime heureAvant = evenementCible != null ? evenementCible.heure
                : (cible == null ? null : cible.getHeureLocale());
        Evenement aAjouter = new Evenement(cibleId, request.type(), request.heure(),
                null, 0, true, cible == null);
        List<Evenement> essais = new ArrayList<>(effectifs);
        if (cibleId == null) {
            if (essais.stream().anyMatch(e -> e.type == request.type()))
                throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE, "Un pointage effectif de ce type existe déjà");
            essais.add(aAjouter);
        } else {
            essais.removeIf(e -> cibleId.equals(e.pointageId));
            essais.add(aAjouter);
        }
        essais.sort(Comparator.comparing(e -> e.heure));
        Evenement entree = essais.stream().filter(e -> e.type == TypePointage.ENTREE).findFirst().orElse(null);
        Evenement sortie = essais.stream().filter(e -> e.type == TypePointage.SORTIE).findFirst().orElse(null);
        if (sortie != null && (entree == null || !entree.heure.isBefore(sortie.heure)))
            throw new ApiException(CodeErreur.CORRECTION_POINTAGE_INVALIDE,
                    "Le départ doit être postérieur à une arrivée enregistrée ou corrigée");

        CorrectionPointage correction = new CorrectionPointage();
        correction.setUtilisateur(u);
        correction.setDateLocale(date);
        correction.setType(request.type());
        correction.setPointageCibleId(cibleId);
        correction.setCibleEstCorrection(cibleEstCorrection);
        correction.setHeureCorrigee(request.heure().withSecond(0).withNano(0));
        correction.setMotif(request.motif().trim());
        correction.setAdminId(adminId);
        corrections.save(correction);
        String detail = request.type() + " " + date + " " + (heureAvant == null ? "pointage manquant" : heureAvant + " → ")
                + correction.getHeureCorrigee();
        audit.enregistrer(ActionAudit.CORRECTION_POINTAGE_CREEE, adminId, correction.getId(), detail);
        return CorrectionPointageResponse.depuis(correction);
    }

    @Transactional(readOnly=true)
    public List<CorrectionPointageResponse> historiqueCorrections(UUID utilisateurId, LocalDate date) {
        utilisateurs.findById(utilisateurId).orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        return corrections.findByUtilisateurIdAndDateLocaleOrderByCreeLeDesc(utilisateurId, date)
                .stream().map(CorrectionPointageResponse::depuis).toList();
    }

    private PresenceJourResponse calculer(Utilisateur u, LocalDate date, java.time.ZonedDateTime maintenant,
            HoraireJour horaire, List<Pointage> bruts, List<CorrectionPointage> changements,
            JourFerie ferie, List<PeriodeAbsence> absences, boolean convoque) {
        List<Evenement> events = evenements(bruts, changements);
        PeriodeAbsence absence = absences.isEmpty() ? null : absences.get(0);
        boolean desactivePourDate = !u.isActif() && u.getDesactiveLe() != null
                && !date.isBefore(u.getDesactiveLe().atZone(parametres.fuseau()).toLocalDate());
        boolean absenceComplete = absence != null && absence.getPeriodeJournee() == PeriodeJournee.JOURNEE_COMPLETE;
        boolean presenceReelle = !events.isEmpty();
        boolean avantDebutSuivi = avantDebutSuivi(u, date, horaire);
        boolean travailAttendu = (horaire.getTypeJour() == TypeJour.TRAVAILLE
                || (horaire.getTypeJour() == TypeJour.SUR_CONVOCATION && convoque))
                && ferie == null && !absenceComplete && !desactivePourDate && !avantDebutSuivi;

        StatutPresenceJournee statut;
        String contexte = null;
        boolean aVerifier = false;
        if (avantDebutSuivi && !presenceReelle) {
            statut = StatutPresenceJournee.AVANT_EMBAUCHE;
        } else if (desactivePourDate && !presenceReelle) {
            statut = StatutPresenceJournee.COMPTE_DESACTIVE;
        } else if (presenceReelle) {
            Evenement entree = events.stream().filter(e -> e.type == TypePointage.ENTREE).findFirst().orElse(null);
            Evenement sortie = events.stream().filter(e -> e.type == TypePointage.SORTIE).findFirst().orElse(null);
            boolean jourClos = jourClos(date, maintenant, horaire);
            if (entree != null && sortie != null) statut = StatutPresenceJournee.PRESENT;
            else if (entree == null) {
                statut = StatutPresenceJournee.POINTAGE_INCOMPLET;
                aVerifier = true;
            } else if (jourClos) {
                statut = StatutPresenceJournee.POINTAGE_INCOMPLET;
                aVerifier = true;
            } else statut = StatutPresenceJournee.EN_COURS;
            if (ferie != null) contexte = "Pointage effectué un jour férié : " + ferie.getLibelle();
            else if (absence != null) contexte = "Pointage effectué pendant une période approuvée ("
                    + absence.getNature() + " " + absence.getPeriodeJournee() + ")";
            else if (!travailAttendu) contexte = horaire.getTypeJour() == TypeJour.REPOS
                    ? "Pointage enregistré un jour de repos" : "Pointage enregistré sans convocation active";
        } else if (ferie != null) {
            statut = StatutPresenceJournee.JOUR_FERIE; contexte = ferie.getLibelle();
        } else if (horaire.getTypeJour() == TypeJour.REPOS) {
            statut = StatutPresenceJournee.REPOS;
        } else if (horaire.getTypeJour() == TypeJour.SUR_CONVOCATION && !convoque) {
            statut = StatutPresenceJournee.NON_CONVOQUE;
        } else if (absence != null && absence.getPeriodeJournee() == PeriodeJournee.JOURNEE_COMPLETE) {
            statut = absence.getNature() == NatureAbsence.CONGE
                    ? StatutPresenceJournee.CONGE : StatutPresenceJournee.ABSENCE_JUSTIFIEE;
            contexte = absence.getNature().name();
        } else if (!jourClos(date, maintenant, horaire)) {
            statut = StatutPresenceJournee.EN_COURS;
        } else if (absence != null) {
            statut = StatutPresenceJournee.ABSENCE_PARTIELLE;
            contexte = "Absence pendant la demi-journée travaillée; " + absence.getNature()
                    + " approuvé pour l'autre demi-journée";
        } else {
            statut = StatutPresenceJournee.ABSENT;
        }

        Evenement entree = events.stream().filter(e -> e.type == TypePointage.ENTREE).findFirst().orElse(null);
        Evenement sortie = events.stream().filter(e -> e.type == TypePointage.SORTIE).findFirst().orElse(null);
        long duree = entree != null && sortie != null
                ? Math.max(0, Duration.between(entree.heure, sortie.heure).toMinutes() - chevauchementPause(entree.heure, sortie.heure, horaire))
                : -1;
        return new PresenceJourResponse(u.getId(), u.getNom(), u.getPrenom(), date, statut, travailAttendu, contexte,
                absence == null ? null : absence.getNature(), absence == null ? null : absence.getPeriodeJournee(),
                horaire.getHeureDebut(), horaire.getHeureFin(), horaire.limiteArriveeEffective(),
                entree == null ? null : entree.heure, sortie == null ? null : sortie.heure,
                entree == null ? 0 : entree.minutes, sortie == null ? 0 : sortie.minutes,
                duree < 0 ? null : duree, aVerifier, events.stream().map(Evenement::dto).toList());
    }

    private List<Evenement> evenements(List<Pointage> bruts, List<CorrectionPointage> changements) {
        Map<UUID, CorrectionPointage> correctionsPointage = new HashMap<>();
        Map<UUID, CorrectionPointage> correctionsCorrection = new HashMap<>();
        Map<TypePointage, CorrectionPointage> ajouts = new EnumMap<>(TypePointage.class);
        for (CorrectionPointage c : changements) {
            if (c.getPointageCibleId() == null) ajouts.put(c.getType(), c);
            else if (c.isCibleEstCorrection()) correctionsCorrection.put(c.getPointageCibleId(), c);
            else correctionsPointage.put(c.getPointageCibleId(), c);
        }
        List<Evenement> res = new ArrayList<>();
        for (Pointage p : bruts) {
            CorrectionPointage c = correctionsPointage.get(p.getId());
            while (c != null && correctionsCorrection.containsKey(c.getId())) c = correctionsCorrection.get(c.getId());
            LocalTime time = c == null ? p.getHeureLocale() : c.getHeureCorrigee();
            StatutHoraire status = c == null ? p.getStatut() : evaluerCorrection(p.getDateLocale(), time, p.getType()).statut();
            long minutes = c == null ? p.getMinutes() : evaluerCorrection(p.getDateLocale(), time, p.getType()).minutes();
            if (status == StatutHoraire.ARRIVEE_REFUSEE) { status = StatutHoraire.EN_RETARD; }
            res.add(new Evenement(p.getId(), p.getType(), time, status, minutes, c != null, false));
        }
        for (CorrectionPointage base : ajouts.values()) {
            CorrectionPointage c = base;
            while (correctionsCorrection.containsKey(c.getId())) c = correctionsCorrection.get(c.getId());
            EvaluationHoraire evaluation = evaluerCorrection(c.getDateLocale(), c.getHeureCorrigee(), c.getType());
            StatutHoraire status = evaluation.statut() == StatutHoraire.ARRIVEE_REFUSEE
                    ? StatutHoraire.EN_RETARD : evaluation.statut();
            res.add(new Evenement(c.getId(), c.getType(), c.getHeureCorrigee(), status,
                    evaluation.minutes(), true, true));
        }
        res.sort(Comparator.comparing(e -> e.heure));
        return res;
    }

    private EvaluationHoraire evaluerCorrection(LocalDate date, LocalTime heure, TypePointage type) {
        return reglesHoraires.evaluer(date, heure, type);
    }

    /**
     * Le suivi commence à la plus tardive de la date d'embauche et de la création du compte :
     * avant, l'employé ne pouvait pas pointer et ne doit pas être compté absent.
     * Le jour de création n'est pas compté non plus si le compte a été créé après l'heure de début.
     */
    private boolean avantDebutSuivi(Utilisateur u, LocalDate date, HoraireJour horaire) {
        if (u.getDateEmbauche() != null && date.isBefore(u.getDateEmbauche())) return true;
        if (u.getCreeLe() == null) return false;
        var creation = u.getCreeLe().atZone(parametres.fuseau());
        LocalDate jourCreation = creation.toLocalDate();
        if (date.isBefore(jourCreation)) return true;
        return date.equals(jourCreation) && horaire.getHeureDebut() != null
                && creation.toLocalTime().isAfter(horaire.getHeureDebut());
    }

    private static boolean jourClos(LocalDate date, java.time.ZonedDateTime maintenant, HoraireJour horaire) {
        return date.isBefore(maintenant.toLocalDate()) || (date.equals(maintenant.toLocalDate())
                && horaire.getHeureFin() != null && !maintenant.toLocalTime().isBefore(horaire.getHeureFin()));
    }

    private static long chevauchementPause(LocalTime debut, LocalTime fin, HoraireJour horaire) {
        if (horaire.getPauseDebut() == null || horaire.getPauseFin() == null || !debut.isBefore(fin)) return 0;
        LocalTime debutCommun = debut.isAfter(horaire.getPauseDebut()) ? debut : horaire.getPauseDebut();
        LocalTime finCommun = fin.isBefore(horaire.getPauseFin()) ? fin : horaire.getPauseFin();
        return debutCommun.isBefore(finCommun) ? Duration.between(debutCommun, finCommun).toMinutes() : 0;
    }

    private static boolean horaireAttendu(HoraireJour horaire, boolean convoque) {
        return horaire.getTypeJour() != TypeJour.SUR_CONVOCATION || convoque;
    }

    private static <T> Map<JourEmploye, List<T>> grouper(List<T> valeurs,
            java.util.function.Function<T, JourEmploye> cle) {
        Map<JourEmploye, List<T>> resultat = new HashMap<>();
        for (T valeur : valeurs) resultat.computeIfAbsent(cle.apply(valeur), ignored -> new ArrayList<>()).add(valeur);
        return resultat;
    }

    private record JourEmploye(UUID utilisateurId, LocalDate date) {}

    private record Evenement(UUID pointageId, TypePointage type, LocalTime heure,
                             StatutHoraire statut, long minutes, boolean corrige, boolean ajoute) {
        EvenementPresenceResponse dto() {
            return new EvenementPresenceResponse(pointageId, type, heure, statut, minutes, corrige, ajoute);
        }
    }
}
