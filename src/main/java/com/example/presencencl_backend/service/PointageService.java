package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.pointage.PointageRequest;
import com.example.presencencl_backend.dto.pointage.PointageResponse;
import com.example.presencencl_backend.dto.parametres.EvaluationHoraire;
import com.example.presencencl_backend.entity.Pointage;
import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.*;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.PointageRepository;
import com.example.presencencl_backend.repository.ConvocationRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

@Service @RequiredArgsConstructor
public class PointageService {
    private final PointageRepository repository;
    private final ConvocationRepository convocationRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final BorneService borneService;
    private final ParametresService parametresService;
    private final RegleHoraireService regleHoraireService;
    private final AuditService auditService;

    @Transactional
    public PointageResponse pointer(UUID employeId, PointageRequest request) {
        String qrJti = borneService.verifier(request.qrToken());
        Pointage dejaTraite = repository.findByRequestId(request.requestId()).orElse(null);
        if (dejaTraite != null) {
            if (dejaTraite.getUtilisateur().getId().equals(employeId) && dejaTraite.getQrJti().equals(qrJti))
                return PointageResponse.depuis(dejaTraite);
            throw new ApiException(CodeErreur.POINTAGE_DEJA_EFFECTUE);
        }

        Utilisateur employe = utilisateurRepository.verrouillerParId(employeId)
                .filter(Utilisateur::isActif).orElseThrow(() -> new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        ZonedDateTime maintenant = parametresService.maintenant();
        var date = maintenant.toLocalDate();
        if (parametresService.horaire(com.example.presencencl_backend.enumerate.JourSemaine.depuis(date.getDayOfWeek())).getTypeJour() == TypeJour.SUR_CONVOCATION
                && !convocationRepository.existsByUtilisateurIdAndDateTravailAndActiveTrue(employeId, date))
            throw new ApiException(CodeErreur.EMPLOYE_NON_CONVOQUE);
        List<Pointage> aujourdhui = repository.findByUtilisateurIdAndDateLocaleOrderByHorodatageAsc(employeId, date);
        if (aujourdhui.size() >= 2) throw new ApiException(CodeErreur.JOURNEE_TERMINEE);
        if (repository.existsByUtilisateurIdAndQrJti(employeId, qrJti))
            throw new ApiException(CodeErreur.POINTAGE_DEJA_EFFECTUE);

        TypePointage type = aujourdhui.isEmpty() ? TypePointage.ENTREE : TypePointage.SORTIE;
        EvaluationHoraire evaluation = regleHoraireService.evaluer(date, maintenant.toLocalTime(), type);
        if (evaluation.statut() == StatutHoraire.ARRIVEE_REFUSEE)
            throw new ApiException(CodeErreur.ARRIVEE_REFUSEE, evaluation.explication());

        Pointage pointage = new Pointage();
        pointage.setUtilisateur(employe);
        pointage.setDateLocale(date);
        pointage.setHorodatage(maintenant.toInstant());
        pointage.setHeureLocale(maintenant.toLocalTime().withSecond(0).withNano(0));
        pointage.setType(type);
        pointage.setStatut(evaluation.statut());
        pointage.setMinutes(evaluation.minutes());
        pointage.setExplication(evaluation.explication());
        pointage.setQrJti(qrJti);
        pointage.setRequestId(request.requestId());
        repository.save(pointage);
        auditService.enregistrer(ActionAudit.POINTAGE_ENREGISTRE, employeId, pointage.getId(),
                type + " " + date + " " + pointage.getHeureLocale() + " / " + evaluation.statut());
        return PointageResponse.depuis(pointage);
    }

    @Transactional(readOnly = true)
    public List<PointageResponse> mesPointages(UUID employeId, java.time.LocalDate date) {
        var jour = date == null ? parametresService.maintenant().toLocalDate() : date;
        return repository.findByUtilisateurIdAndDateLocaleOrderByHorodatageAsc(employeId, jour)
                .stream().map(PointageResponse::depuis).toList();
    }
}
