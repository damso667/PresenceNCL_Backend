package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.calendrier.AbsenceJustifieeRequest;
import com.example.presencencl_backend.dto.calendrier.AnnulationPeriodeRequest;
import com.example.presencencl_backend.dto.calendrier.CalendrierResponse;
import com.example.presencencl_backend.dto.calendrier.CreationCongeAdminRequest;
import com.example.presencencl_backend.dto.calendrier.DecisionCongeRequest;
import com.example.presencencl_backend.dto.calendrier.JourFerieRequest;
import com.example.presencencl_backend.dto.calendrier.JourFerieResponse;
import com.example.presencencl_backend.dto.calendrier.PeriodeAbsenceRequest;
import com.example.presencencl_backend.dto.calendrier.PeriodeAbsenceResponse;
import com.example.presencencl_backend.entity.JourFerie;
import com.example.presencencl_backend.entity.PeriodeAbsence;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.NatureAbsence;
import com.example.presencencl_backend.enumerate.OrigineJourFerie;
import com.example.presencencl_backend.enumerate.OriginePeriodeAbsence;
import com.example.presencencl_backend.enumerate.PeriodeJournee;
import com.example.presencencl_backend.enumerate.StatutPeriodeAbsence;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.JourFerieRepository;
import com.example.presencencl_backend.repository.PeriodeAbsenceRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Règles de gestion des jours fériés, demandes de congé et absences justifiées. */
@Service
@RequiredArgsConstructor
public class CalendrierService {

    private static final int TAILLE_PAGE_MAX = 100;
    private static final List<StatutPeriodeAbsence> PERIODES_RESERVEES =
            List.of(StatutPeriodeAbsence.EN_ATTENTE, StatutPeriodeAbsence.APPROUVEE);

    private final JourFerieRepository jourFerieRepository;
    private final PeriodeAbsenceRepository periodeRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final AuditService auditService;
    private final ParametresService parametresService;

    @Transactional(readOnly = true)
    public CalendrierResponse calendrierPersonnel(UUID utilisateurId, LocalDate debut, LocalDate fin) {
        verifierPlage(debut, fin, true);
        List<JourFerieResponse> jours = jourFerieRepository
                .findByActifTrueAndDateBetweenOrderByDateAsc(debut, fin).stream()
                .map(JourFerieResponse::depuis).toList();
        List<PeriodeAbsenceResponse> periodes = periodeRepository.chevauchantPourUtilisateur(
                        utilisateurId, debut, fin, PERIODES_RESERVEES).stream()
                .map(PeriodeAbsenceResponse::depuis).toList();
        return new CalendrierResponse(debut, fin, jours, periodes);
    }

    @Transactional(readOnly = true)
    public List<PeriodeAbsenceResponse> mesDemandes(UUID utilisateurId) {
        return periodeRepository.pourUtilisateur(utilisateurId).stream().map(PeriodeAbsenceResponse::depuis).toList();
    }

    @Transactional
    public PeriodeAbsenceResponse demanderConge(UUID utilisateurId, PeriodeAbsenceRequest requete) {
        Utilisateur employe = verrouillerUtilisateurActif(utilisateurId);
        verifierPeriode(requete.dateDebut(), requete.dateFin(), requete.periodeJournee());
        verifierApresEmbauche(employe, requete.dateDebut());
        verifierAbsenceLibre(utilisateurId, requete.dateDebut(), requete.dateFin(), requete.periodeJournee(), null);

        PeriodeAbsence periode = nouvellePeriode(employe, NatureAbsence.CONGE,
                StatutPeriodeAbsence.EN_ATTENTE, OriginePeriodeAbsence.DEMANDE_EMPLOYE,
                requete.dateDebut(), requete.dateFin(), requete.periodeJournee(),
                normaliser(requete.motif()), normaliser(requete.commentaire()));
        periodeRepository.save(periode);
        auditService.enregistrer(ActionAudit.DEMANDE_CONGE_CREEE, utilisateurId, periode.getId(), details(periode));
        return PeriodeAbsenceResponse.depuis(periode);
    }

    @Transactional
    public PeriodeAbsenceResponse annulerDemande(UUID utilisateurId, UUID periodeId) {
        PeriodeAbsence periode = periodeRepository.trouverAvecUtilisateur(periodeId)
                .orElseThrow(() -> new ApiException(CodeErreur.PERIODE_ABSENCE_INTROUVABLE));
        if (!periode.getUtilisateur().getId().equals(utilisateurId)) {
            throw new ApiException(CodeErreur.ACTION_NON_AUTORISEE);
        }
        utilisateurRepository.verrouillerParId(utilisateurId)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        periode = periodeRepository.verrouillerAvecUtilisateur(periodeId)
                .orElseThrow(() -> new ApiException(CodeErreur.PERIODE_ABSENCE_INTROUVABLE));
        if (periode.getStatut() != StatutPeriodeAbsence.EN_ATTENTE) {
            throw new ApiException(CodeErreur.DEMANDE_DEJA_TRAITEE,
                    "Seule une demande en attente peut être annulée");
        }
        periode.setStatut(StatutPeriodeAbsence.ANNULEE);
        periode.setDecidePar(utilisateurId);
        periode.setDecideLe(java.time.Instant.now());
        auditService.enregistrer(ActionAudit.DEMANDE_CONGE_ANNULEE, utilisateurId, periodeId, details(periode));
        return PeriodeAbsenceResponse.depuis(periode);
    }

    @Transactional(readOnly = true)
    public PageResponse<PeriodeAbsenceResponse> rechercherPeriodesAdmin(LocalDate debut, LocalDate fin,
                                                                        StatutPeriodeAbsence statut,
                                                                        UUID utilisateurId,
                                                                        int page, int taille) {
        if (debut == null || fin == null) {
            LocalDate aujourdhui = parametresService.maintenant().toLocalDate();
            debut = debut == null ? aujourdhui.withDayOfYear(1) : debut;
            fin = fin == null ? aujourdhui.withDayOfYear(aujourdhui.lengthOfYear()) : fin;
        }
        verifierPlage(debut, fin, true);
        verifierPagination(page, taille);
        Pageable pageable = PageRequest.of(page, taille,
                Sort.by(Sort.Direction.DESC, "creeLe").and(Sort.by("id")));
        Page<PeriodeAbsence> resultat = periodeRepository.rechercherAdmin(debut, fin, statut, utilisateurId, pageable);
        return PageResponse.depuis(resultat, PeriodeAbsenceResponse::depuis);
    }

    @Transactional
    public PeriodeAbsenceResponse decider(UUID adminId, UUID periodeId, DecisionCongeRequest requete) {
        PeriodeAbsence initiale = periodeRepository.trouverAvecUtilisateur(periodeId)
                .orElseThrow(() -> new ApiException(CodeErreur.PERIODE_ABSENCE_INTROUVABLE));
        UUID employeId = initiale.getUtilisateur().getId();
        verrouillerUtilisateurActif(employeId);
        PeriodeAbsence periode = periodeRepository.verrouillerAvecUtilisateur(periodeId)
                .orElseThrow(() -> new ApiException(CodeErreur.PERIODE_ABSENCE_INTROUVABLE));
        if (periode.getNature() != NatureAbsence.CONGE || periode.getOrigine() != OriginePeriodeAbsence.DEMANDE_EMPLOYE) {
            throw new ApiException(CodeErreur.DECISION_INVALIDE,
                    "Seule une demande de congé envoyée par un employé peut recevoir cette décision");
        }
        if (periode.getStatut() != StatutPeriodeAbsence.EN_ATTENTE) {
            throw new ApiException(CodeErreur.DEMANDE_DEJA_TRAITEE);
        }
        StatutPeriodeAbsence decision = requete.decision();
        if (decision != StatutPeriodeAbsence.APPROUVEE && decision != StatutPeriodeAbsence.REFUSEE) {
            throw new ApiException(CodeErreur.DECISION_INVALIDE);
        }
        if (decision == StatutPeriodeAbsence.APPROUVEE) {
            verifierApresEmbauche(periode.getUtilisateur(), periode.getDateDebut());
            verifierAbsenceLibre(employeId, periode.getDateDebut(), periode.getDateFin(),
                    periode.getPeriodeJournee(), periodeId);
        }
        periode.setStatut(decision);
        periode.setDecidePar(adminId);
        periode.setDecideLe(java.time.Instant.now());
        periode.setCommentaireDecision(normaliser(requete.commentaire()));
        auditService.enregistrer(ActionAudit.DEMANDE_CONGE_DECIDEE, adminId, periodeId,
                decision + " : " + details(periode)
                        + (normaliser(requete.commentaire()) == null ? "" : " ; commentaire : " + normaliser(requete.commentaire())));
        return PeriodeAbsenceResponse.depuis(periode);
    }

    @Transactional
    public PeriodeAbsenceResponse annulerParAdmin(UUID adminId, UUID periodeId, AnnulationPeriodeRequest requete) {
        PeriodeAbsence initiale = periodeRepository.trouverAvecUtilisateur(periodeId)
                .orElseThrow(() -> new ApiException(CodeErreur.PERIODE_ABSENCE_INTROUVABLE));
        UUID employeId = initiale.getUtilisateur().getId();
        utilisateurRepository.verrouillerParId(employeId)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        PeriodeAbsence periode = periodeRepository.verrouillerAvecUtilisateur(periodeId)
                .orElseThrow(() -> new ApiException(CodeErreur.PERIODE_ABSENCE_INTROUVABLE));
        if (periode.getStatut() != StatutPeriodeAbsence.APPROUVEE
                && periode.getStatut() != StatutPeriodeAbsence.EN_ATTENTE) {
            throw new ApiException(CodeErreur.DEMANDE_DEJA_TRAITEE);
        }
        periode.setStatut(StatutPeriodeAbsence.ANNULEE);
        periode.setDecidePar(adminId);
        periode.setDecideLe(java.time.Instant.now());
        periode.setCommentaireDecision(requete.motif().trim());
        auditService.enregistrer(ActionAudit.PERIODE_ABSENCE_ANNULEE_ADMIN, adminId, periodeId,
                details(periode) + " ; motif d'annulation : " + requete.motif().trim());
        return PeriodeAbsenceResponse.depuis(periode);
    }

    @Transactional
    public PeriodeAbsenceResponse accorderConge(UUID adminId, CreationCongeAdminRequest requete) {
        Utilisateur employe = verrouillerUtilisateurActif(requete.utilisateurId());
        verifierPeriode(requete.dateDebut(), requete.dateFin(), requete.periodeJournee());
        verifierApresEmbauche(employe, requete.dateDebut());
        verifierAbsenceLibre(employe.getId(), requete.dateDebut(), requete.dateFin(), requete.periodeJournee(), null);
        PeriodeAbsence periode = nouvellePeriode(employe, NatureAbsence.CONGE,
                StatutPeriodeAbsence.APPROUVEE, OriginePeriodeAbsence.SAISIE_ADMIN,
                requete.dateDebut(), requete.dateFin(), requete.periodeJournee(),
                normaliser(requete.motif()), normaliser(requete.commentaire()));
        periode.setDecidePar(adminId);
        periode.setDecideLe(java.time.Instant.now());
        periodeRepository.save(periode);
        auditService.enregistrer(ActionAudit.CONGE_ACCORDE, adminId, periode.getId(), details(periode));
        return PeriodeAbsenceResponse.depuis(periode);
    }

    @Transactional
    public PeriodeAbsenceResponse enregistrerAbsenceJustifiee(UUID adminId, AbsenceJustifieeRequest requete) {
        Utilisateur employe = verrouillerUtilisateurActif(requete.utilisateurId());
        verifierPeriode(requete.dateDebut(), requete.dateFin(), requete.periodeJournee());
        verifierApresEmbauche(employe, requete.dateDebut());
        verifierAbsenceLibre(employe.getId(), requete.dateDebut(), requete.dateFin(), requete.periodeJournee(), null);
        PeriodeAbsence periode = nouvellePeriode(employe, NatureAbsence.ABSENCE_JUSTIFIEE,
                StatutPeriodeAbsence.APPROUVEE, OriginePeriodeAbsence.SAISIE_ADMIN,
                requete.dateDebut(), requete.dateFin(), requete.periodeJournee(),
                normaliser(requete.motif()), normaliser(requete.commentaire()));
        periode.setDecidePar(adminId);
        periode.setDecideLe(java.time.Instant.now());
        periodeRepository.save(periode);
        // L'audit ne reprend pas le motif/commentaire, qui peut contenir une information sensible.
        auditService.enregistrer(ActionAudit.ABSENCE_JUSTIFIEE_ENREGISTREE, adminId, periode.getId(), details(periode));
        return PeriodeAbsenceResponse.depuis(periode);
    }

    @Transactional(readOnly = true)
    public List<JourFerieResponse> joursFeriesPublics(LocalDate debut, LocalDate fin) {
        LocalDate[] plage = plageParDefaut(debut, fin);
        verifierPlage(plage[0], plage[1], true);
        return jourFerieRepository.findByActifTrueAndDateBetweenOrderByDateAsc(plage[0], plage[1])
                .stream().map(JourFerieResponse::depuis).toList();
    }

    @Transactional(readOnly = true)
    public List<JourFerieResponse> joursFeriesAdmin(LocalDate debut, LocalDate fin) {
        LocalDate[] plage = plageParDefaut(debut, fin);
        verifierPlage(plage[0], plage[1], true);
        return jourFerieRepository.findByDateBetweenOrderByDateAsc(plage[0], plage[1])
                .stream().map(JourFerieResponse::depuis).toList();
    }

    @Transactional
    public JourFerieResponse creerJourFerie(UUID adminId, JourFerieRequest requete) {
        if (jourFerieRepository.findByDate(requete.date()).isPresent()) {
            throw new ApiException(CodeErreur.JOUR_FERIE_DEJA_EXISTANT);
        }
        JourFerie jour = new JourFerie();
        jour.setDate(requete.date());
        jour.setLibelle(requete.libelle().trim());
        jour.setOrigine(requete.origine() == null ? OrigineJourFerie.ENTREPRISE : requete.origine());
        jour.setActif(true);
        jourFerieRepository.save(jour);
        auditService.enregistrer(ActionAudit.JOUR_FERIE_CREE, adminId, jour.getId(),
                jour.getDate() + " : " + jour.getLibelle() + " (" + jour.getOrigine() + ")");
        return JourFerieResponse.depuis(jour);
    }

    @Transactional
    public JourFerieResponse modifierJourFerie(UUID adminId, UUID jourId, JourFerieRequest requete) {
        JourFerie jour = trouverJourFerie(jourId);
        if (!jour.getDate().equals(requete.date()) && jourFerieRepository.existsByDateAndIdNot(requete.date(), jourId)) {
            throw new ApiException(CodeErreur.JOUR_FERIE_DEJA_EXISTANT);
        }
        String avant = jour.getDate() + " : " + jour.getLibelle() + " (" + jour.getOrigine() + ")";
        jour.setDate(requete.date());
        jour.setLibelle(requete.libelle().trim());
        if (requete.origine() != null) {
            jour.setOrigine(requete.origine());
        }
        // un jour officiel genere garde son code : deplace (ex : par decret), il ne sera pas recree a sa date d'origine
        auditService.enregistrer(ActionAudit.JOUR_FERIE_MODIFIE, adminId, jourId,
                avant + " → " + jour.getDate() + " : " + jour.getLibelle() + " (" + jour.getOrigine() + ")");
        return JourFerieResponse.depuis(jour);
    }

    @Transactional
    public JourFerieResponse desactiverJourFerie(UUID adminId, UUID jourId) {
        JourFerie jour = trouverJourFerie(jourId);
        if (!jour.isActif()) {
            return JourFerieResponse.depuis(jour);
        }
        jour.setActif(false);
        auditService.enregistrer(ActionAudit.JOUR_FERIE_DESACTIVE, adminId, jourId,
                jour.getDate() + " : " + jour.getLibelle());
        return JourFerieResponse.depuis(jour);
    }

    @Transactional
    public JourFerieResponse reactiverJourFerie(UUID adminId, UUID jourId) {
        JourFerie jour = trouverJourFerie(jourId);
        if (jour.isActif()) {
            return JourFerieResponse.depuis(jour);
        }
        jour.setActif(true);
        auditService.enregistrer(ActionAudit.JOUR_FERIE_REACTIVE, adminId, jourId,
                jour.getDate() + " : " + jour.getLibelle());
        return JourFerieResponse.depuis(jour);
    }

    private Utilisateur verrouillerUtilisateurActif(UUID id) {
        Utilisateur utilisateur = utilisateurRepository.verrouillerParId(id)
                .orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        if (!utilisateur.isActif()) {
            throw new ApiException(CodeErreur.EMPLOYE_INACTIF);
        }
        return utilisateur;
    }

    private JourFerie trouverJourFerie(UUID id) {
        return jourFerieRepository.findById(id)
                .orElseThrow(() -> new ApiException(CodeErreur.JOUR_FERIE_INTROUVABLE));
    }

    private static PeriodeAbsence nouvellePeriode(Utilisateur utilisateur, NatureAbsence nature,
                                                   StatutPeriodeAbsence statut, OriginePeriodeAbsence origine,
                                                   LocalDate debut, LocalDate fin, PeriodeJournee partie,
                                                   String motif, String commentaire) {
        PeriodeAbsence periode = new PeriodeAbsence();
        periode.setUtilisateur(utilisateur);
        periode.setNature(nature);
        periode.setStatut(statut);
        periode.setOrigine(origine);
        periode.setDateDebut(debut);
        periode.setDateFin(fin);
        periode.setPeriodeJournee(partie);
        periode.setMotif(motif);
        periode.setCommentaire(commentaire);
        return periode;
    }

    private void verifierAbsenceLibre(UUID utilisateurId, LocalDate debut, LocalDate fin,
                                      PeriodeJournee partie, UUID periodeIgnoree) {
        List<PeriodeAbsence> chevauchements = periodeRepository.chevauchantPourUtilisateur(
                utilisateurId, debut, fin, PERIODES_RESERVEES);
        for (PeriodeAbsence existante : chevauchements) {
            if (Objects.equals(existante.getId(), periodeIgnoree)) continue;
            if (chevauche(existante, debut, fin, partie)) {
                throw new ApiException(CodeErreur.CHEVAUCHEMENT_ABSENCE,
                        "La période demandée chevauche une période " + existante.getStatut().name().toLowerCase());
            }
        }
    }

    private static boolean chevauche(PeriodeAbsence existante, LocalDate debut, LocalDate fin,
                                     PeriodeJournee partie) {
        LocalDate intersectionDebut = existante.getDateDebut().isAfter(debut) ? existante.getDateDebut() : debut;
        LocalDate intersectionFin = existante.getDateFin().isBefore(fin) ? existante.getDateFin() : fin;
        if (intersectionDebut.isAfter(intersectionFin)) return false;
        boolean memeJourUnique = intersectionDebut.equals(intersectionFin)
                && existante.getDateDebut().equals(existante.getDateFin())
                && debut.equals(fin);
        if (memeJourUnique && existante.getPeriodeJournee() != PeriodeJournee.JOURNEE_COMPLETE
                && partie != PeriodeJournee.JOURNEE_COMPLETE
                && existante.getPeriodeJournee() != partie) {
            return false;
        }
        return true;
    }

    private static void verifierPeriode(LocalDate debut, LocalDate fin, PeriodeJournee partie) {
        verifierPlage(debut, fin, false);
        if (debut.isBefore(fin) && partie != PeriodeJournee.JOURNEE_COMPLETE) {
            throw new ApiException(CodeErreur.PERIODE_INVALIDE,
                    "Une demi-journée doit concerner une seule date");
        }
    }

    private static void verifierApresEmbauche(Utilisateur employe, LocalDate dateDebut) {
        if (employe.getDateEmbauche() != null && dateDebut.isBefore(employe.getDateEmbauche())) {
            throw new ApiException(CodeErreur.PERIODE_AVANT_EMBAUCHE);
        }
    }

    private static void verifierPlage(LocalDate debut, LocalDate fin, boolean limiterUnAn) {
        if (debut == null || fin == null || debut.isAfter(fin)) {
            throw new ApiException(CodeErreur.PERIODE_INVALIDE, "La date de début doit précéder ou égaler la date de fin");
        }
        if (limiterUnAn && ChronoUnit.DAYS.between(debut, fin) > 366) {
            throw new ApiException(CodeErreur.PERIODE_CALENDRIER_TROP_LONGUE);
        }
    }

    private LocalDate[] plageParDefaut(LocalDate debut, LocalDate fin) {
        LocalDate aujourdHui = parametresService.maintenant().toLocalDate();
        return new LocalDate[]{debut == null ? aujourdHui.withDayOfYear(1) : debut,
                fin == null ? aujourdHui.withDayOfYear(aujourdHui.lengthOfYear()) : fin};
    }

    private static String normaliser(String valeur) {
        if (valeur == null || valeur.isBlank()) return null;
        return valeur.trim();
    }

    private static String details(PeriodeAbsence periode) {
        return periode.getNature() + " " + periode.getDateDebut() + ".." + periode.getDateFin()
                + " " + periode.getPeriodeJournee() + " [" + periode.getStatut() + "]";
    }

    private static void verifierPagination(int page, int taille) {
        if (page < 0 || taille < 1 || taille > TAILLE_PAGE_MAX) {
            throw new ApiException(CodeErreur.REQUETE_INVALIDE,
                    "La page doit être positive et la taille comprise entre 1 et " + TAILLE_PAGE_MAX);
        }
    }
}

