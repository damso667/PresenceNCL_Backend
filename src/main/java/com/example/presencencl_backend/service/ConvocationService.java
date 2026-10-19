package com.example.presencencl_backend.service;
import com.example.presencencl_backend.dto.calendrier.*;
import com.example.presencencl_backend.entity.Convocation;
import com.example.presencencl_backend.enumerate.*;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.ConvocationRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service @RequiredArgsConstructor
/**
 * Service métier responsable de ConvocationService dans le traitement des présences.
 */
public class ConvocationService {
    private final ConvocationRepository convocations;
    private final UtilisateurRepository utilisateurs;
    private final ParametresService parametres;
    private final AuditService audit;

    @Transactional
    public ConvocationResponse creer(UUID adminId, ConvocationRequest req) {
        var employe=utilisateurs.findById(req.utilisateurId()).filter(u->u.isActif()&&u.getRole()==Role.EMPLOYE)
                .orElseThrow(()->new ApiException(CodeErreur.UTILISATEUR_INTROUVABLE));
        var jour=JourSemaine.depuis(req.dateTravail().getDayOfWeek());
        if (jour!=JourSemaine.SAMEDI || parametres.horaire(jour).getTypeJour()!=TypeJour.SUR_CONVOCATION)
            throw new ApiException(CodeErreur.CONVOCATION_DATE_INVALIDE);
        if (convocations.existsByUtilisateurIdAndDateTravailAndActiveTrue(employe.getId(),req.dateTravail()))
            throw new ApiException(CodeErreur.CONVOCATION_DEJA_EXISTANTE);
        Convocation c=new Convocation(); c.setUtilisateur(employe); c.setDateTravail(req.dateTravail()); c.setCreePar(adminId);
        convocations.save(c); audit.enregistrer(ActionAudit.CONVOCATION_CREEE,adminId,c.getId(),req.dateTravail().toString());
        return ConvocationResponse.depuis(c);
    }
    @Transactional(readOnly=true)
    public List<ConvocationResponse> lister(LocalDate date) {
        if(date==null) date=parametres.maintenant().toLocalDate();
        return convocations.findByDateTravailOrderByUtilisateurNomAsc(date).stream().map(ConvocationResponse::depuis).toList();
    }
    @Transactional
    public void annuler(UUID adminId, UUID id) {
        Convocation c=convocations.findById(id).orElseThrow(()->new ApiException(CodeErreur.CONVOCATION_INTROUVABLE));
        if(!c.isActive()) throw new ApiException(CodeErreur.DEMANDE_DEJA_TRAITEE);
        c.setActive(false); audit.enregistrer(ActionAudit.CONVOCATION_ANNULEE,adminId,id,c.getDateTravail().toString());
    }
}
