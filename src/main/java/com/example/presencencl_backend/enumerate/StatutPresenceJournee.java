package com.example.presencencl_backend.enumerate;

/** Situation calculée d'un employé pour une date locale de l'entreprise. */
public enum StatutPresenceJournee {
    PRESENT,
    ABSENT,
    EN_COURS,
    POINTAGE_INCOMPLET,
    CONGE,
    ABSENCE_JUSTIFIEE,
    CONGE_PARTIEL,
    ABSENCE_JUSTIFIEE_PARTIELLE,
    ABSENCE_PARTIELLE,
    COMPTE_DESACTIVE,
    JOUR_FERIE,
    REPOS,
    NON_CONVOQUE,
    AVANT_EMBAUCHE
}
