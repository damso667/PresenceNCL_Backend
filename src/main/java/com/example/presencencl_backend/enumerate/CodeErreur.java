package com.example.presencencl_backend.enumerate;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Codes d'erreur stables renvoyes au front (champ "code" de ApiResponse).
 */
@Getter
public enum CodeErreur {

    // --- Generiques
    REQUETE_INVALIDE(HttpStatus.BAD_REQUEST, "Requête invalide"),
    VALIDATION(HttpStatus.BAD_REQUEST, "Certains champs sont invalides"),
    NON_AUTHENTIFIE(HttpStatus.UNAUTHORIZED, "Authentification requise"),
    JETON_INVALIDE(HttpStatus.UNAUTHORIZED, "Jeton d'accès invalide ou expiré"),
    ACCES_REFUSE(HttpStatus.FORBIDDEN, "Accès refusé"),
    RESSOURCE_INTROUVABLE(HttpStatus.NOT_FOUND, "Ressource introuvable"),
    CONFLIT_DONNEES(HttpStatus.CONFLICT, "Conflit avec des données existantes"),
    ERREUR_INTERNE(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue"),

    // --- Authentification
    IDENTIFIANTS_INVALIDES(HttpStatus.UNAUTHORIZED,
            "Identifiants invalides. Après plusieurs échecs, le compte est verrouillé temporairement"),
    COMPTE_DESACTIVE(HttpStatus.FORBIDDEN, "Ce compte est désactivé. Contactez l'administrateur"),
    MOT_DE_PASSE_A_CHANGER(HttpStatus.FORBIDDEN, "Vous devez changer votre mot de passe avant de continuer"),
    SESSION_INVALIDE(HttpStatus.UNAUTHORIZED, "Session invalide, veuillez vous reconnecter"),
    SESSION_EXPIREE(HttpStatus.UNAUTHORIZED, "Session expirée, veuillez vous reconnecter"),
    ENTREPRISE_SUSPENDUE(HttpStatus.FORBIDDEN,
            "L'accès de votre entreprise est suspendu. Contactez votre administrateur"),
    TROP_DE_TENTATIVES(HttpStatus.TOO_MANY_REQUESTS,
            "Trop de tentatives de connexion. Réessayez dans quelques minutes"),
    CODE_ENTREPRISE_REQUIS(HttpStatus.BAD_REQUEST,
            "Le code entreprise est obligatoire. Mettez à jour l'application puis saisissez le code fourni par votre entreprise"),

    // --- Appareil (telephone de l'employe)
    APPAREIL_REQUIS(HttpStatus.BAD_REQUEST, "L'identifiant de l'appareil est obligatoire pour un employé"),
    APPAREIL_NON_RECONNU(HttpStatus.FORBIDDEN,
            "Cet appareil n'est pas celui associé à votre compte. Contactez l'administrateur"),
    APPAREIL_DEJA_ASSOCIE(HttpStatus.CONFLICT, "Cet appareil est déjà associé à un autre compte"),

    // --- Mot de passe
    MOT_DE_PASSE_ACTUEL_INCORRECT(HttpStatus.BAD_REQUEST, "Le mot de passe actuel est incorrect"),
    MOT_DE_PASSE_IDENTIQUE(HttpStatus.BAD_REQUEST, "Le nouveau mot de passe doit être différent de l'ancien"),
    MOT_DE_PASSE_TROP_FAIBLE(HttpStatus.BAD_REQUEST, "Le mot de passe ne respecte pas la politique de sécurité"),

    // --- Comptes
    UTILISATEUR_INTROUVABLE(HttpStatus.NOT_FOUND, "Utilisateur introuvable"),
    EMAIL_DEJA_UTILISE(HttpStatus.CONFLICT, "Cet email est déjà utilisé"),
    MATRICULE_DEJA_UTILISE(HttpStatus.CONFLICT, "Ce matricule est déjà utilisé"),

    // --- Gestion des employes
    ACTION_SUR_SOI_INTERDITE(HttpStatus.FORBIDDEN,
            "Vous ne pouvez pas effectuer cette action sur votre propre compte"),
    DERNIER_ADMIN(HttpStatus.CONFLICT,
            "Impossible : ce compte est le dernier administrateur actif"),
    COMPTE_DEJA_DESACTIVE(HttpStatus.CONFLICT, "Ce compte est déjà désactivé"),
    COMPTE_DEJA_ACTIF(HttpStatus.CONFLICT, "Ce compte est déjà actif"),

    // --- Parametres de l'entreprise
    PARAMETRES_INVALIDES(HttpStatus.BAD_REQUEST, "Paramètres invalides"),
    HORAIRE_INVALIDE(HttpStatus.BAD_REQUEST, "Horaire invalide"),

    // --- Congés, absences et calendrier
    PERIODE_INVALIDE(HttpStatus.BAD_REQUEST, "Période de dates invalide"),
    PERIODE_ABSENCE_INTROUVABLE(HttpStatus.NOT_FOUND, "Demande ou période d'absence introuvable"),
    ACTION_NON_AUTORISEE(HttpStatus.FORBIDDEN, "Cette action n'est pas autorisée pour cet utilisateur"),
    CHEVAUCHEMENT_ABSENCE(HttpStatus.CONFLICT, "Cette période chevauche une autre demande ou absence de l'employé"),
    DEMANDE_DEJA_TRAITEE(HttpStatus.CONFLICT, "Cette demande a déjà été traitée"),
    DECISION_INVALIDE(HttpStatus.BAD_REQUEST, "La décision doit être APPROUVEE ou REFUSEE"),
    EMPLOYE_INACTIF(HttpStatus.CONFLICT, "Un employé inactif ne peut pas recevoir de nouvelle période d'absence"),
    JOUR_FERIE_INTROUVABLE(HttpStatus.NOT_FOUND, "Jour férié introuvable"),
    JOUR_FERIE_DEJA_EXISTANT(HttpStatus.CONFLICT, "Un jour férié existe déjà à cette date"),
    PERIODE_CALENDRIER_TROP_LONGUE(HttpStatus.BAD_REQUEST, "La période de consultation du calendrier ne peut dépasser 366 jours"),
    PERIODE_AVANT_EMBAUCHE(HttpStatus.BAD_REQUEST, "La période ne peut pas commencer avant la date d'embauche de l'employé"),

    // --- Borne QR et pointages
    QR_INVALIDE(HttpStatus.BAD_REQUEST, "Le QR code est invalide ou expiré"),
    ARRIVEE_REFUSEE(HttpStatus.FORBIDDEN, "L'heure limite d'arrivée est dépassée"),
    POINTAGE_DEJA_EFFECTUE(HttpStatus.CONFLICT, "Ce pointage a déjà été effectué"),
    JOURNEE_TERMINEE(HttpStatus.CONFLICT, "Les deux pointages de la journée sont déjà enregistrés"),
    AUCUNE_ARRIVEE(HttpStatus.CONFLICT, "Une arrivée doit être enregistrée avant le départ"),
    BORNE_NON_CONFIGUREE(HttpStatus.SERVICE_UNAVAILABLE, "Le compte de la borne n'est pas configuré"),
    ROLE_BORNE_RESERVE(HttpStatus.BAD_REQUEST, "Le rôle BORNE est réservé au compte configuré au démarrage"),
    EMPLOYE_NON_CONVOQUE(HttpStatus.FORBIDDEN, "Cet employé n'est pas convoqué pour travailler ce samedi"),
    CONVOCATION_INTROUVABLE(HttpStatus.NOT_FOUND, "Convocation introuvable"),
    CONVOCATION_DEJA_EXISTANTE(HttpStatus.CONFLICT, "Cet employé est déjà convoqué à cette date"),
    CONVOCATION_DATE_INVALIDE(HttpStatus.BAD_REQUEST, "Une convocation ne peut être créée que pour un samedi travaillé"),
    CORRECTION_POINTAGE_INVALIDE(HttpStatus.BAD_REQUEST, "La correction de pointage est invalide"),
    CORRECTION_POINTAGE_INTROUVABLE(HttpStatus.NOT_FOUND, "Pointage introuvable pour cette correction"),
    CORRECTION_MOTIF_REQUIS(HttpStatus.BAD_REQUEST, "Un motif est obligatoire pour corriger un pointage"),
    FORMAT_RAPPORT_INVALIDE(HttpStatus.BAD_REQUEST, "Le format du rapport doit être PDF ou DOCX"),

    // --- Console du proprietaire de la plateforme
    ENTREPRISE_INTROUVABLE(HttpStatus.NOT_FOUND, "Entreprise introuvable"),
    CODE_ENTREPRISE_DEJA_UTILISE(HttpStatus.CONFLICT, "Ce code entreprise est déjà utilisé"),
    FUSEAU_HORAIRE_INVALIDE(HttpStatus.BAD_REQUEST, "Fuseau horaire inconnu (format IANA, ex : Africa/Douala)"),
    PAYS_INVALIDE(HttpStatus.BAD_REQUEST, "Code pays invalide : utilisez le code ISO à 2 lettres majuscules (ex : CM)");

    private final HttpStatus statut;
    private final String messageParDefaut;

    CodeErreur(HttpStatus statut, String messageParDefaut) {
        this.statut = statut;
        this.messageParDefaut = messageParDefaut;
    }
}
