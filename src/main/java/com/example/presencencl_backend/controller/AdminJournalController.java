package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.dto.PageResponse;
import com.example.presencencl_backend.dto.journal.JournalEntrepriseResponse;
import com.example.presencencl_backend.enumerate.CategorieJournal;
import com.example.presencencl_backend.service.JournalEntrepriseService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Journal de l'entreprise courante pour l'admin (rôle ADMIN imposé par SecurityConfig sur /api/admin/**).
 */
@RestController
@RequestMapping("/api/admin/journal")
@RequiredArgsConstructor
public class AdminJournalController {

    private final JournalEntrepriseService journalEntrepriseService;

    /**
     * @param categorie facultative (CONNEXIONS, COMPTES, POINTAGES, CONGES, CALENDRIER, ENTREPRISE)
     * @param du        facultatif, AAAA-MM-JJ inclus (fuseau de l'entreprise)
     * @param au        facultatif, AAAA-MM-JJ inclus (fuseau de l'entreprise)
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<JournalEntrepriseResponse>>> consulter(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int taille,
            @RequestParam(required = false) CategorieJournal categorie,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return ResponseEntity.ok(ApiResponse.ok("Journal de l'entreprise",
                journalEntrepriseService.consulter(page, taille, categorie, du, au)));
    }
}
