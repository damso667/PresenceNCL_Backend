package com.example.presencencl_backend.controller;

import com.example.presencencl_backend.dto.rapport.RapportFichier;
import com.example.presencencl_backend.enumerate.StatutPresenceJournee;
import com.example.presencencl_backend.service.ExportRapportService;
import com.example.presencencl_backend.service.RapportPresenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController @RequestMapping("/api/admin/rapports") @RequiredArgsConstructor
/**
 * Contrôleur REST exposant les opérations AdminRapportController de l’API.
 */
public class AdminRapportController {
    private final RapportPresenceService rapportService;
    private final ExportRapportService exportService;

    @GetMapping("/presences")
    public ResponseEntity<ByteArrayResource> exporter(@RequestParam LocalDate debut,
            @RequestParam LocalDate fin, @RequestParam(defaultValue="PDF") String format,
            @RequestParam(required=false) UUID utilisateurId,
            @RequestParam(required=false) StatutPresenceJournee statut) {
        RapportFichier rapport = exportService.exporter(rapportService.preparer(debut, fin, utilisateurId, statut), format);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(rapport.typeContenu()))
                .contentLength(rapport.contenu().length)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(rapport.nomFichier()).build().toString())
                .body(new ByteArrayResource(rapport.contenu()));
    }
}
