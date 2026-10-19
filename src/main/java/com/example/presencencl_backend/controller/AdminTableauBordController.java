package com.example.presencencl_backend.controller;
import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.rapport.TableauBordResponse;
import com.example.presencencl_backend.service.TableauBordService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController @RequestMapping("/api/admin/tableau-de-bord") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminTableauBordController de l’API.
 */
public class AdminTableauBordController {
    private final TableauBordService service;
    @GetMapping
    public ResponseEntity<ApiResponse<TableauBordResponse>> consulter(@RequestParam(required=false) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.ok("Tableau de bord des présences", service.consulter(date)));
    }
}
