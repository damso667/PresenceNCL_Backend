package com.example.presencencl_backend.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

import java.io.IOException;

/**
 * Premier filtre de chaque requete : part d'un contexte ferme et le vide en sortie, pour qu'un thread du serveur
 * ne garde jamais l'entreprise d'une requete precedente. L'entreprise est posee ensuite par JwtUtilisateurConverter.
 */
public class FiltreContexteEntreprise implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        ContexteEntreprise.vider();
        try {
            chain.doFilter(request, response);
        } finally {
            ContexteEntreprise.vider();
        }
    }
}
