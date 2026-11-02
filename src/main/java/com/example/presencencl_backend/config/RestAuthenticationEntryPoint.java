package com.example.presencencl_backend.config;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.EntrepriseSuspendueException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * Reponse 401 au format ApiResponse (jeton absent, invalide, expire ou revoque),
 * ou 403 ENTREPRISE_SUSPENDUE quand le jeton est valide mais l'entreprise suspendue.
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonMapper jsonMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        CodeErreur code;
        if (authException instanceof EntrepriseSuspendueException) {
            code = CodeErreur.ENTREPRISE_SUSPENDUE;
        } else if (authException instanceof InvalidBearerTokenException) {
            code = CodeErreur.JETON_INVALIDE;
        } else {
            code = CodeErreur.NON_AUTHENTIFIE;
        }
        response.setStatus(code.getStatut().value());
        if (code.getStatut().value() == HttpServletResponse.SC_UNAUTHORIZED) {
            response.setHeader("WWW-Authenticate", "Bearer");
        }
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getOutputStream(), ApiResponse.erreur(code.name(), code.getMessageParDefaut()));
    }
}
