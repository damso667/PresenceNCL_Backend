package com.example.presencencl_backend.config;

import com.example.presencencl_backend.dto.ApiResponse;
import com.example.presencencl_backend.enumerate.CodeErreur;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * Reponse 403 au format ApiResponse. Indique explicitement au front quand le mot de passe doit d'abord etre change.
 */
@Component
@RequiredArgsConstructor
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean mdpAChanger = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> JwtUtilisateurConverter.AUTORITE_MDP_A_CHANGER.equals(a.getAuthority()));
        CodeErreur code = mdpAChanger ? CodeErreur.MOT_DE_PASSE_A_CHANGER : CodeErreur.ACCES_REFUSE;

        response.setStatus(code.getStatut().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getOutputStream(), ApiResponse.erreur(code.name(), code.getMessageParDefaut()));
    }
}
