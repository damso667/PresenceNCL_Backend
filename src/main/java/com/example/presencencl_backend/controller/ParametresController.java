package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.parametres.ParametresResponse;
import com.example.presencencl_backend.service.ParametresService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consultation des horaires par tout utilisateur connecte (l'application mobile affiche l'horaire du jour).
 */
@RestController
@RequestMapping("/api/parametres")
@RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations ParametresController de l’API.
 */
public class ParametresController {

    private final ParametresService parametresService;

    @GetMapping
    public ResponseEntity<ApiResponse<ParametresResponse>> consulter() {
        return ResponseEntity.ok(ApiResponse.ok("Paramètres de l'entreprise", parametresService.consulter()));
    }
}
