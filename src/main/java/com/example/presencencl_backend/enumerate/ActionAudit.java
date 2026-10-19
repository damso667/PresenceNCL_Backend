package com.example.presencencl_backend.enumerate;

/**
 * Evenements traces dans le journal d'audit.
 */
public enum ActionAudit {
    CONNEXION_REUSSIE,
    CONNEXION_ECHOUEE,
    COMPTE_VERROUILLE,
    APPAREIL_LIE,
    APPAREIL_REFUSE,
    REUTILISATION_REFRESH_TOKEN,
    DECONNEXION,
    MOT_DE_PASSE_MODIFIE,
    MOT_DE_PASSE_REINITIALISE,
    COMPTE_CREE,
    COMPTE_DEVERROUILLE,
    APPAREIL_REINITIALISE,
    ADMIN_INITIAL_CREE,

    // --- Gestion des employes
    UTILISATEUR_MODIFIE,
    ROLE_MODIFIE,
    COMPTE_DESACTIVE,
    COMPTE_REACTIVE,
    PROFIL_MODIFIE,

    // --- Parametres de l'entreprise
    PARAMETRES_MODIFIES,
    HORAIRE_MODIFIE
}
