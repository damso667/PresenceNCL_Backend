package com.example.presencencl_backend.enumerate;

/**
 * Resultat de la comparaison d'une heure de pointage avec l'horaire du jour.
 */
public enum StatutHoraire {
    // --- Arrivee
    /** Arrive avant l'heure de debut (autorise, visible dans les rapports). */
    EN_AVANCE,
    /** Arrive entre l'heure de debut et la fin de la tolerance. */
    A_L_HEURE,
    /** Arrive apres la tolerance mais avant l'heure limite d'arrivee. */
    EN_RETARD,
    /** Arrive apres l'heure limite d'arrivee : l'entree est refusee. */
    ARRIVEE_REFUSEE,

    // --- Depart
    /** Part avant l'heure de fin. */
    DEPART_ANTICIPE,
    /** Part a l'heure de fin ou apres. */
    DEPART_A_L_HEURE,

    // --- Jour
    /** Jour de repos : aucun horaire ne s'applique. */
    JOUR_NON_TRAVAILLE
}
