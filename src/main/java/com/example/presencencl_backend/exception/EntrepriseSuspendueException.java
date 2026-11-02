package com.example.presencencl_backend.exception;

import org.springframework.security.core.AuthenticationException;

/**
 * Jeton valide, mais l'entreprise de l'utilisateur est suspendue : levee par JwtUtilisateurConverter,
 * convertie en 403 ENTREPRISE_SUSPENDUE par RestAuthenticationEntryPoint.
 */
public class EntrepriseSuspendueException extends AuthenticationException {

    public EntrepriseSuspendueException() {
        super("Entreprise suspendue");
    }
}
