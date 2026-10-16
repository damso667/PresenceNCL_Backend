package com.example.presencencl_backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Format unique de toutes les reponses de l'API (succes comme erreurs).
 *
 * @param succes     true si la requete a abouti
 * @param message    message lisible pour l'utilisateur
 * @param donnees    contenu de la reponse (absent en cas d'erreur)
 * @param code       code d'erreur stable, exploitable par le front (absent en cas de succes)
 * @param erreurs    erreurs de validation par champ (absent si aucune)
 * @param horodatage date de la reponse
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean succes,
        String message,
        T donnees,
        String code,
        Map<String, String> erreurs,
        Instant horodatage
) {

    public static <T> ApiResponse<T> ok(String message, T donnees) {
        return new ApiResponse<>(true, message, donnees, null, null, Instant.now());
    }

    public static ApiResponse<Void> ok(String message) {
        return ok(message, null);
    }

    public static ApiResponse<Void> erreur(String code, String message) {
        return erreur(code, message, null);
    }

    public static ApiResponse<Void> erreur(String code, String message, Map<String, String> erreurs) {
        return new ApiResponse<>(false, message, null, code, erreurs, Instant.now());
    }
}
