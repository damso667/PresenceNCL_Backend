package com.example.presencencl_backend.service;

import java.util.Locale;

/**
 * Mise en forme des saisies avant enregistrement, pour que l'unicite et la recherche soient fiables.
 */
public final class Normalisation {

    private Normalisation() {
    }

    /** Email en minuscules : "Paul@X.com" et "paul@x.com" sont le meme compte. */
    public static String email(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Matricule en majuscules, ou null s'il est absent / vide. */
    public static String matricule(String matricule) {
        return estVide(matricule) ? null : matricule.trim().toUpperCase(Locale.ROOT);
    }

    /** Telephone sans espaces superflus, ou null s'il est absent / vide. */
    public static String telephone(String telephone) {
        return estVide(telephone) ? null : telephone.trim().replaceAll("\\s+", " ");
    }

    /** Texte optionnel : espaces retires, null s'il est vide. */
    public static String texte(String valeur) {
        return estVide(valeur) ? null : valeur.trim();
    }

    private static boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
