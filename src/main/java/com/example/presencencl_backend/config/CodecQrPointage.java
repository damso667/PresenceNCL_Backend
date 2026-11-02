package com.example.presencencl_backend.config;

import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

/**
 * Encodeur / decodeur des QR de pointage, signes avec une cle DERIVEE de JWT_SECRET (differente de celle des
 * access tokens) : un QR n'est jamais accepte comme access token, et un access token jamais accepte comme QR.
 * <p>
 * Volontairement un record et non un bean de type {@link JwtDecoder} / {@link JwtEncoder} : le serveur de
 * ressources Spring Security ne doit trouver qu'un seul decodeur (celui des access tokens).
 */
public record CodecQrPointage(JwtEncoder encodeur, JwtDecoder decodeur) {
}
