package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.pointage.QrBorneResponse;
import com.example.presencencl_backend.service.BorneService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController @RequestMapping("/api/borne") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations BorneController de l’API.
 */
public class BorneController {
    private final BorneService service;
    @GetMapping("/qr")
    public ResponseEntity<ApiResponse<QrBorneResponse>> qr(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.ok("QR de pointage renouvelé", service.generer(UUID.fromString(jwt.getSubject()))));
    }
}
