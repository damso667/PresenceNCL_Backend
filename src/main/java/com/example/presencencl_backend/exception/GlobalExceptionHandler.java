package com.example.presencencl_backend.exception;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.enumerate.CodeErreur;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Transforme toutes les exceptions en ApiResponse. Aucun detail technique (stacktrace, SQL...) n'est renvoye au client.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> gererApiException(ApiException ex) {
        return construire(ex.getCode(), ex.getMessage());
    }

    /**
     * Doublon (23505) ou reference vers une donnee liee (23503) : vrai conflit cote client -> 409.
     * Toute autre violation (CHECK, NOT NULL...) est un bug serveur : 500 + log d'erreur, pour ne pas le masquer.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> gererViolationIntegrite(DataIntegrityViolationException ex) {
        String etatSql = ex.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : null;
        if ("23505".equals(etatSql) || "23503".equals(etatSql)) {
            log.warn("Conflit de données : {}", ex.getMostSpecificCause().getMessage());
            return construire(CodeErreur.CONFLIT_DONNEES, CodeErreur.CONFLIT_DONNEES.getMessageParDefaut());
        }
        log.error("Contrainte de base de données violée (bug serveur)", ex);
        return construire(CodeErreur.ERREUR_INTERNE, CodeErreur.ERREUR_INTERNE.getMessageParDefaut());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> gererConflitConcurrent(OptimisticLockingFailureException ex) {
        return construire(CodeErreur.CONFLIT_DONNEES, "Les données ont été modifiées entre-temps, veuillez réessayer");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> gererAccesRefuse(AccessDeniedException ex) {
        return construire(CodeErreur.ACCES_REFUSE, CodeErreur.ACCES_REFUSE.getMessageParDefaut());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> gererNonAuthentifie(AuthenticationException ex) {
        return construire(CodeErreur.NON_AUTHENTIFIE, CodeErreur.NON_AUTHENTIFIE.getMessageParDefaut());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> gererErreurInattendue(Exception ex) {
        log.error("Erreur inattendue", ex);
        return construire(CodeErreur.ERREUR_INTERNE, CodeErreur.ERREUR_INTERNE.getMessageParDefaut());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        for (FieldError erreur : ex.getBindingResult().getFieldErrors()) {
            erreurs.putIfAbsent(erreur.getField(), erreur.getDefaultMessage());
        }
        CodeErreur code = CodeErreur.VALIDATION;
        return ResponseEntity.status(code.getStatut())
                .body(ApiResponse.erreur(code.name(), code.getMessageParDefaut(), erreurs));
    }

    /** Erreurs MVC standard (JSON mal forme, methode non supportee, route inconnue...). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        CodeErreur code = switch (statusCode.value()) {
            case 401 -> CodeErreur.NON_AUTHENTIFIE;
            case 403 -> CodeErreur.ACCES_REFUSE;
            case 404 -> CodeErreur.RESSOURCE_INTROUVABLE;
            default -> statusCode.is5xxServerError() ? CodeErreur.ERREUR_INTERNE : CodeErreur.REQUETE_INVALIDE;
        };
        String message = switch (statusCode.value()) {
            case 405 -> "Méthode HTTP non autorisée pour cette route";
            case 415 -> "Type de contenu non supporté (utilisez application/json)";
            default -> code.getMessageParDefaut();
        };
        return super.handleExceptionInternal(ex, ApiResponse.erreur(code.name(), message), headers, statusCode, request);
    }

    private ResponseEntity<ApiResponse<Void>> construire(CodeErreur code, String message) {
        return ResponseEntity.status(code.getStatut()).body(ApiResponse.erreur(code.name(), message));
    }
}
