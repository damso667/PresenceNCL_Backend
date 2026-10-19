package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.pointage.PointageRequest;
import com.example.presencencl_backend.dto.pointage.PointageResponse;
import com.example.presencencl_backend.service.PointageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController @RequestMapping("/api/pointages") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations PointageController de l’API.
 */
public class PointageController {
    private final PointageService service;
    @PostMapping
    public ResponseEntity<ApiResponse<PointageResponse>> pointer(@AuthenticationPrincipal Jwt jwt,
                                                                    @Valid @RequestBody PointageRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Pointage enregistré", service.pointer(UUID.fromString(jwt.getSubject()), request)));
    }
    @GetMapping("/moi")
    public ResponseEntity<ApiResponse<List<PointageResponse>>> mesPointages(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.ok("Mes pointages", service.mesPointages(UUID.fromString(jwt.getSubject()), date)));
    }
}
