package com.example.presencencl_backend.config;

import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

/**
 * Encodeur / decodeur des jetons de la console du proprietaire de la plateforme, signes avec une cle DERIVEE de
 * JWT_SECRET (differente de celle des access tokens et des QR) et portant l'audience
 * {@value JwtConfig#AUDIENCE_PLATEFORME} : un jeton plateforme n'est jamais accepte par l'espace d'une entreprise,
 * et un access token d'entreprise jamais accepte par la console.
 * <p>
 * Volontairement un record et non un bean de type {@link JwtDecoder} / {@link JwtEncoder} : la chaine de securite
 * des entreprises ne doit trouver qu'un seul decodeur (celui des access tokens). La chaine /api/plateforme/** utilise
 * explicitement ce decodeur (SecurityConfig).
 */
public record CodecJwtPlateforme(JwtEncoder encodeur, JwtDecoder decodeur) {
}
