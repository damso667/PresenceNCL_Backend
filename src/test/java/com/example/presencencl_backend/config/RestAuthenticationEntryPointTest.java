package com.example.presencencl_backend.config;

import com.example.presencencl_backend.exception.EntrepriseSuspendueException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Codes HTTP et codes d'erreur renvoyes quand l'authentification echoue (sans Spring).
 */
class RestAuthenticationEntryPointTest {

    private final RestAuthenticationEntryPoint entryPoint = new RestAuthenticationEntryPoint(JsonMapper.builder().build());

    @Test
    void entrepriseSuspendueDonne403() throws Exception {
        MockHttpServletResponse reponse = commencer(new EntrepriseSuspendueException());

        assertThat(reponse.getStatus()).isEqualTo(403);
        assertThat(reponse.getContentAsString()).contains("\"code\":\"ENTREPRISE_SUSPENDUE\"")
                .contains("L'accès de votre entreprise est suspendu");
        assertThat(reponse.getHeader("WWW-Authenticate")).isNull();
    }

    @Test
    void jetonInvalideDonne401() throws Exception {
        MockHttpServletResponse reponse = commencer(new InvalidBearerTokenException("Session révoquée"));

        assertThat(reponse.getStatus()).isEqualTo(401);
        assertThat(reponse.getContentAsString()).contains("\"code\":\"JETON_INVALIDE\"");
        assertThat(reponse.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
    }

    @Test
    void jetonAbsentDonne401NonAuthentifie() throws Exception {
        MockHttpServletResponse reponse = commencer(new InsufficientAuthenticationException("absent"));

        assertThat(reponse.getStatus()).isEqualTo(401);
        assertThat(reponse.getContentAsString()).contains("\"code\":\"NON_AUTHENTIFIE\"");
    }

    private MockHttpServletResponse commencer(AuthenticationException exception) throws Exception {
        MockHttpServletResponse reponse = new MockHttpServletResponse();
        entryPoint.commence(new MockHttpServletRequest(), reponse, exception);
        return reponse;
    }
}
