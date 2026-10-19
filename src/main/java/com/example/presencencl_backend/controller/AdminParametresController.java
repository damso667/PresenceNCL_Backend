package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.parametres.EvaluationHoraire;
import com.example.presencencl_backend.dto.parametres.HoraireJourResponse;
import com.example.presencencl_backend.dto.parametres.ModificationHoraireRequest;
import com.example.presencencl_backend.dto.parametres.ModificationParametresRequest;
import com.example.presencencl_backend.dto.parametres.ParametresResponse;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.TypePointage;
import com.example.presencencl_backend.service.ParametresService;
import com.example.presencencl_backend.service.RegleHoraireService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.UUID;

/**
 * Modification des parametres et des horaires (role ADMIN exige par SecurityConfig sur /api/admin/**).
 */
@RestController
@RequestMapping("/api/admin/parametres")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminParametresController de l’API.
 */
public class AdminParametresController {

    private final ParametresService parametresService;
    private final RegleHoraireService regleHoraireService;

    @PutMapping
    public ResponseEntity<ApiResponse<ParametresResponse>> modifierParametres(@AuthenticationPrincipal Jwt jwt,
                                                                              @Valid @RequestBody ModificationParametresRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Paramètres mis à jour",
                parametresService.modifierParametres(adminId(jwt), requete)));
    }

    /** Exemple : PUT /api/admin/parametres/horaires/SAMEDI */
    @PutMapping("/horaires/{jour}")
    public ResponseEntity<ApiResponse<HoraireJourResponse>> modifierHoraire(@AuthenticationPrincipal Jwt jwt,
                                                                            @PathVariable JourSemaine jour,
                                                                            @Valid @RequestBody ModificationHoraireRequest requete) {
        return ResponseEntity.ok(ApiResponse.ok("Horaire du " + jour + " mis à jour",
                parametresService.modifierHoraire(adminId(jwt), jour, requete)));
    }

    /**
     * Simule un pointage pour verifier les regles, sans rien enregistrer.
     * Exemple : GET /api/admin/parametres/simulation?date=2026-10-19&amp;heure=09:10&amp;type=ENTREE
     * Sans date ni heure : maintenant, dans le fuseau de l'entreprise.
     */
    @GetMapping("/simulation")
    public ResponseEntity<ApiResponse<EvaluationHoraire>> simuler(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime heure,
            @RequestParam(defaultValue = "ENTREE") TypePointage type) {
        ZonedDateTime maintenant = parametresService.maintenant();
        LocalDate jour = date != null ? date : maintenant.toLocalDate();
        LocalTime moment = heure != null ? heure : maintenant.toLocalTime();
        EvaluationHoraire evaluation = regleHoraireService.evaluer(jour, moment, type);
        return ResponseEntity.ok(ApiResponse.ok(evaluation.explication(), evaluation));
    }

    private static UUID adminId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
