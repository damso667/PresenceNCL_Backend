package com.example.presencencl_backend.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
/**
 * Configuration Spring dédiée à SecurityConfig.
 */
public class SecurityConfig {

    private static final Set<String> ROUTES_PUBLIQUES =
            Set.of("/api/auth/connexion", "/api/auth/rafraichir", "/api/auth/deconnexion");

    /** Console du proprietaire de la plateforme : chaine de securite dediee (jetons d'une autre famille). */
    static final String ROUTES_PLATEFORME = "/api/plateforme/**";
    static final String ROUTE_CONNEXION_PLATEFORME = "/api/plateforme/auth/connexion";

    private final SecuriteProperties props;
    private final JwtUtilisateurConverter jwtUtilisateurConverter;
    private final JwtPlateformeConverter jwtPlateformeConverter;
    private final CodecJwtPlateforme codecJwtPlateforme;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;

    /**
     * Chaine de la console plateforme, evaluee en premier et limitee a {@value #ROUTES_PLATEFORME} : seul le
     * decodeur plateforme (cle derivee + audience dediee) y est utilise, donc un access token d'entreprise y est
     * toujours refuse (401). Memes reponses JSON d'erreur et meme CORS que la chaine des entreprises.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain chainePlateforme(HttpSecurity http) throws Exception {
        http
                .securityMatcher(ROUTES_PLATEFORME)
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, ROUTE_CONNEXION_PLATEFORME).permitAll()
                        .anyRequest().hasRole("PLATEFORME"))
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(bearerTokenResolverPlateforme())
                        .jwt(jwt -> jwt
                                .decoder(codecJwtPlateforme.decodeur())
                                .jwtAuthenticationConverter(jwtPlateformeConverter))
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // API sans etat : pas de session serveur, pas de cookie -> CSRF sans objet
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")))
                .authorizeHttpRequests(auth -> auth
                        // traite par chainePlateforme ; ceinture et bretelles si l'ordre des chaines changeait
                        .requestMatchers(ROUTES_PLATEFORME).denyAll()
                        .requestMatchers(HttpMethod.POST, ROUTES_PUBLIQUES.toArray(String[]::new)).permitAll()
                        .requestMatchers("/actuator/health", "/error").permitAll()
                        // accessibles meme avec un mot de passe temporaire
                        .requestMatchers("/api/auth/mot-de-passe", "/api/auth/moi").authenticated()
                        .requestMatchers("/api/borne/**").hasRole("BORNE")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/pointages/**").hasAnyRole("EMPLOYE", "ADMIN")
                        .anyRequest().hasAnyRole("EMPLOYE", "ADMIN"))
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(bearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtUtilisateurConverter))
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    /**
     * Ignore l'en-tete Authorization sur les routes publiques : un access token expire envoye par erreur
     * (intercepteur HTTP du mobile) ne doit pas bloquer la connexion ou le rafraichissement.
     */
    private BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver parDefaut = new DefaultBearerTokenResolver();
        return request -> ROUTES_PUBLIQUES.contains(request.getRequestURI()) ? null : parDefaut.resolve(request);
    }

    /** Meme principe pour la connexion a la console : un ancien jeton envoye par erreur ne la bloque pas. */
    private static BearerTokenResolver bearerTokenResolverPlateforme() {
        DefaultBearerTokenResolver parDefaut = new DefaultBearerTokenResolver();
        return request -> ROUTE_CONNEXION_PLATEFORME.equals(request.getRequestURI()) ? null : parDefaut.resolve(request);
    }

    /** BCrypt (cout 12). Le prefixe {bcrypt} stocke en base permet de changer d'algorithme plus tard sans casser les comptes. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(props.corsOriginesAutorisees());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(false);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
