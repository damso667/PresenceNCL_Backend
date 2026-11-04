package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.calendrier.AbsenceJustifieeRequest;
import com.example.presencencl_backend.dto.calendrier.AnnulationPeriodeRequest;
import com.example.presencencl_backend.dto.calendrier.CreationCongeAdminRequest;
import com.example.presencencl_backend.dto.calendrier.DecisionCongeRequest;
import com.example.presencencl_backend.dto.calendrier.GenerationJoursFeriesResponse;
import com.example.presencencl_backend.dto.calendrier.JourFerieRequest;
import com.example.presencencl_backend.dto.calendrier.JourFerieResponse;
import com.example.presencencl_backend.dto.calendrier.PeriodeAbsenceResponse;
import com.example.presencencl_backend.enumerate.StatutPeriodeAbsence;
import com.example.presencencl_backend.service.CalendrierService;
import com.example.presencencl_backend.service.JoursFeriesOfficielsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Gestion réservée à l'administrateur (SecurityConfig protège /api/admin/**). */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminCalendrierController de l’API.
 */
public class AdminCalendrierController {

    private final CalendrierService calendrierService;
    private final JoursFeriesOfficielsService joursFeriesOfficielsService;

    @GetMapping("/periodes-absence")
    public ResponseEntity<ApiResponse<PageResponse<PeriodeAbsenceResponse>>> rechercherPeriodes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin,
            @RequestParam(required = false) StatutPeriodeAbsence statut,
            @RequestParam(required = false) UUID utilisateurId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return ResponseEntity.ok(ApiResponse.ok("Demandes et périodes d'absence",
                calendrierService.rechercherPeriodesAdmin(debut, fin, statut, utilisateurId, page, taille)));
    }

    @PostMapping("/conges")
    public ResponseEntity<ApiResponse<PeriodeAbsenceResponse>> accorderConge(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreationCongeAdminRequest requete) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Congé accordé",
                calendrierService.accorderConge(id(jwt), requete)));
    }

    @PatchMapping("/conges/{id}/decision")
    public ResponseEntity<ApiResponse<PeriodeAbsenceResponse>> decider(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody DecisionCongeRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Décision enregistrée",
                calendrierService.decider(id(jwt), id, requete)));
    }

    @PatchMapping("/periodes-absence/{id}/annuler")
    public ResponseEntity<ApiResponse<PeriodeAbsenceResponse>> annulerPeriode(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody AnnulationPeriodeRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Période annulée et conservée dans l'historique",
                calendrierService.annulerParAdmin(id(jwt), id, requete)));
    }

    @PostMapping("/absences-justifiees")
    public ResponseEntity<ApiResponse<PeriodeAbsenceResponse>> enregistrerAbsenceJustifiee(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AbsenceJustifieeRequest requete) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Absence justifiée enregistrée",
                calendrierService.enregistrerAbsenceJustifiee(id(jwt), requete)));
    }

    @GetMapping("/jours-feries")
    public ResponseEntity<ApiResponse<List<JourFerieResponse>>> joursFeries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return ResponseEntity.ok(ApiResponse.ok("Jours fériés, actifs et désactivés",
                calendrierService.joursFeriesAdmin(debut, fin)));
    }

    @PostMapping("/jours-feries")
    public ResponseEntity<ApiResponse<JourFerieResponse>> creerJourFerie(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody JourFerieRequest requete) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Jour férié créé",
                calendrierService.creerJourFerie(id(jwt), requete)));
    }

    /**
     * Genere les jours feries officiels manquants pour une annee, selon le pays de l'entreprise (sans toucher aux
     * jours existants). Pays sans calendrier connu : rien n'est genere (calendrierDisponible = false).
     * Exemple : POST /api/admin/jours-feries/generer?annee=2027
     */
    @PostMapping("/jours-feries/generer")
    public ResponseEntity<ApiResponse<GenerationJoursFeriesResponse>> genererJoursFeries(
            @AuthenticationPrincipal Jwt jwt, @RequestParam int annee) {
        GenerationJoursFeriesResponse resultat = joursFeriesOfficielsService.generer(id(jwt), annee);
        String message = resultat.calendrierDisponible()
                ? resultat.crees().size() + " jour(s) férié(s) officiel(s) créé(s) pour " + annee
                : GenerationJoursFeriesResponse.MESSAGE_CALENDRIER_INDISPONIBLE;
        return ResponseEntity.ok(ApiResponse.ok(message, resultat));
    }

    @PutMapping("/jours-feries/{id}")
    public ResponseEntity<ApiResponse<JourFerieResponse>> modifierJourFerie(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody JourFerieRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Jour férié modifié",
                calendrierService.modifierJourFerie(id(jwt), id, requete)));
    }

    @PatchMapping("/jours-feries/{id}/desactiver")
    public ResponseEntity<ApiResponse<JourFerieResponse>> desactiverJourFerie(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Jour férié désactivé",
                calendrierService.desactiverJourFerie(id(jwt), id)));
    }

    @PatchMapping("/jours-feries/{id}/reactiver")
    public ResponseEntity<ApiResponse<JourFerieResponse>> reactiverJourFerie(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Jour férié réactivé",
                calendrierService.reactiverJourFerie(id(jwt), id)));
    }

    private static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

