package com.example.presencencl_backend.dto.employe;

/**
 * Expressions de validation partagees par les DTO.
 */
public final class FormatsValidation {

    /** Chiffres, espaces et + initial (ex : +237 6 99 99 99 99). Champ vide accepte (= pas de telephone). */
    public static final String TELEPHONE = "^\\s*(\\+?[0-9][0-9 ]{7,28})?\\s*$";
    public static final String MESSAGE_TELEPHONE = "Numéro de téléphone invalide (ex : +237 699 99 99 99)";

    /** Lettres, chiffres, - ou _. Champ vide accepte (= pas de matricule). */
    public static final String MATRICULE = "^\\s*[A-Za-z0-9_-]*\\s*$";
    public static final String MESSAGE_MATRICULE = "Le matricule ne doit contenir que lettres, chiffres, - ou _";

    private FormatsValidation() {
    }
}
