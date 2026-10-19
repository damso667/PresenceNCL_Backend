package com.example.presencencl_backend.enumerate;

/**
 * Nature d'un jour de la semaine.
 */
public enum TypeJour {
    /** Tout le monde est attendu : une absence sera comptee. */
    TRAVAILLE,
    /** Seuls les employes convoques par l'admin sont attendus (ex : samedi). */
    SUR_CONVOCATION,
    /** Personne n'est attendu. */
    REPOS
}
