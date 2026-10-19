package com.example.presencencl_backend.controller;
import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.calendrier.*;
import com.example.presencencl_backend.service.ConvocationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
@RestController @RequestMapping("/api/admin/convocations") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminConvocationController de l’API.
 */
public class AdminConvocationController {
    private final ConvocationService service;
    @PostMapping public ResponseEntity<ApiResponse<ConvocationResponse>> creer(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ConvocationRequest req){
        return ResponseEntity.ok(ApiResponse.ok("Convocation créée",service.creer(UUID.fromString(jwt.getSubject()),req)));
    }
    @GetMapping public ResponseEntity<ApiResponse<List<ConvocationResponse>>> lister(@RequestParam(required=false) LocalDate date){
        return ResponseEntity.ok(ApiResponse.ok("Convocations",service.lister(date)));
    }
    @DeleteMapping("/{id}") public ResponseEntity<ApiResponse<Void>> annuler(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
        service.annuler(UUID.fromString(jwt.getSubject()),id); return ResponseEntity.ok(ApiResponse.ok("Convocation annulée"));
    }
}
