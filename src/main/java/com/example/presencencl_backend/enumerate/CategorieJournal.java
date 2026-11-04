package com.example.presencencl_backend.enumerate;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Categories du journal de l'entreprise (vue admin). Chaque action d'audit hors console plateforme
 * ({@code PLATEFORME_*}) appartient a exactement une categorie (verifie par CategorieJournalTest : une nouvelle
 * action doit etre classee ici).
 */
public enum CategorieJournal {

    CONNEXIONS(EnumSet.of(
            ActionAudit.CONNEXION_REUSSIE,
            ActionAudit.CONNEXION_ECHOUEE,
            ActionAudit.COMPTE_VERROUILLE,
            ActionAudit.APPAREIL_LIE,
            ActionAudit.APPAREIL_REFUSE,
            ActionAudit.REUTILISATION_REFRESH_TOKEN,
            ActionAudit.DECONNEXION)),

    COMPTES(EnumSet.of(
            ActionAudit.COMPTE_CREE,
            ActionAudit.UTILISATEUR_MODIFIE,
            ActionAudit.ROLE_MODIFIE,
            ActionAudit.COMPTE_DESACTIVE,
            ActionAudit.COMPTE_REACTIVE,
            ActionAudit.COMPTE_DEVERROUILLE,
            ActionAudit.MOT_DE_PASSE_MODIFIE,
            ActionAudit.MOT_DE_PASSE_REINITIALISE,
            ActionAudit.PROFIL_MODIFIE,
            ActionAudit.ADMIN_INITIAL_CREE,
            ActionAudit.BORNE_INITIALE_CREEE,
            ActionAudit.APPAREIL_REINITIALISE)),

    POINTAGES(EnumSet.of(
            ActionAudit.POINTAGE_ENREGISTRE,
            ActionAudit.POINTAGE_REFUSE,
            ActionAudit.CORRECTION_POINTAGE_CREEE,
            ActionAudit.CONVOCATION_CREEE,
            ActionAudit.CONVOCATION_ANNULEE,
            ActionAudit.QR_BORNE_EMIS)),

    CONGES(EnumSet.of(
            ActionAudit.DEMANDE_CONGE_CREEE,
            ActionAudit.DEMANDE_CONGE_ANNULEE,
            ActionAudit.DEMANDE_CONGE_DECIDEE,
            ActionAudit.CONGE_ACCORDE,
            ActionAudit.ABSENCE_JUSTIFIEE_ENREGISTREE,
            ActionAudit.PERIODE_ABSENCE_ANNULEE_ADMIN)),

    CALENDRIER(EnumSet.of(
            ActionAudit.PARAMETRES_MODIFIES,
            ActionAudit.HORAIRE_MODIFIE,
            ActionAudit.JOUR_FERIE_CREE,
            ActionAudit.JOUR_FERIE_MODIFIE,
            ActionAudit.JOUR_FERIE_DESACTIVE,
            ActionAudit.JOUR_FERIE_REACTIVE,
            ActionAudit.JOURS_FERIES_GENERES)),

    ENTREPRISE(EnumSet.of(
            ActionAudit.ENTREPRISE_CREEE,
            ActionAudit.ENTREPRISE_SUSPENDUE,
            ActionAudit.ENTREPRISE_REACTIVEE));

    /** Prefixe des actions de la console plateforme, jamais montrees a l'admin d'une entreprise. */
    public static final String PREFIXE_PLATEFORME = "PLATEFORME_";

    private final Set<ActionAudit> actions;

    CategorieJournal(EnumSet<ActionAudit> actions) {
        this.actions = Collections.unmodifiableSet(actions);
    }

    public Set<ActionAudit> actions() {
        return actions;
    }

    /** Categorie d'une action ; vide pour les actions de la console plateforme. */
    public static Optional<CategorieJournal> de(ActionAudit action) {
        for (CategorieJournal categorie : values()) {
            if (categorie.actions.contains(action)) {
                return Optional.of(categorie);
            }
        }
        return Optional.empty();
    }

    /** Toutes les actions visibles dans le journal de l'entreprise (tout sauf {@code PLATEFORME_*}). */
    public static Set<ActionAudit> actionsVisibles() {
        EnumSet<ActionAudit> visibles = EnumSet.noneOf(ActionAudit.class);
        for (CategorieJournal categorie : values()) {
            visibles.addAll(categorie.actions);
        }
        return visibles;
    }

    public static boolean estActionPlateforme(ActionAudit action) {
        return action.name().startsWith(PREFIXE_PLATEFORME);
    }
}
