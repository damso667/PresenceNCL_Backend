package com.example.presencencl_backend.config;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Entreprise courante du thread (lue par Hibernate via {@link ResolveurEntrepriseCourante}).
 * <p>
 * <b>Ferme par defaut</b> : sans entreprise definie, l'identifiant {@link #FERME} ne correspond a aucune ligne,
 * donc toute lecture renvoie vide et toute insertion echoue (cle etrangere). Le mode {@link #RACINE} (aucun filtre)
 * n'est jamais implicite : uniquement via {@link #enModeRacine(Supplier)} (connexion, rafraichissement, amorcage).
 * <p>
 * Le contexte est vide au debut et a la fin de chaque requete HTTP ({@link FiltreContexteEntreprise}).
 * Les sessions Hibernate lisent l'entreprise a leur ouverture : poser le contexte AVANT d'ouvrir la transaction.
 * {@link #executerPour} et {@link #enModeRacine} le verifient : appeles dans une transaction deja ouverte, ils
 * echouent (la session deja ouverte garderait l'ancienne entreprise sans que l'appelant le sache).
 */
public final class ContexteEntreprise {

    /** Sentinelle « aucune entreprise » : ne correspond a aucune ligne. */
    public static final UUID FERME = new UUID(0L, 0L);

    /** Sentinelle « toutes les entreprises » : Hibernate n'applique aucun filtre. */
    public static final UUID RACINE = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    static final String MESSAGE_TRANSACTION_OUVERTE = "Contexte d'entreprise modifié dans une transaction déjà ouverte";

    private static final ThreadLocal<UUID> COURANTE = new ThreadLocal<>();

    private ContexteEntreprise() {
    }

    /** Fixe l'entreprise du thread (null = contexte ferme). */
    public static void definir(UUID entrepriseId) {
        if (entrepriseId == null) {
            COURANTE.remove();
        } else {
            COURANTE.set(entrepriseId);
        }
    }

    public static void vider() {
        COURANTE.remove();
    }

    /** Entreprise du thread, ou {@link #FERME} si aucune n'est definie. */
    public static UUID courante() {
        UUID valeur = COURANTE.get();
        return valeur != null ? valeur : FERME;
    }

    /** Entreprise reelle du thread ; refuse le contexte ferme et le mode racine. */
    public static UUID exiger() {
        UUID valeur = courante();
        if (FERME.equals(valeur) || RACINE.equals(valeur)) {
            throw new IllegalStateException("Aucune entreprise courante pour cette opération");
        }
        return valeur;
    }

    public static boolean estRacine(UUID entrepriseId) {
        return RACINE.equals(entrepriseId);
    }

    /** Vraie entreprise : ni absente, ni une des sentinelles {@link #FERME} / {@link #RACINE}. */
    public static boolean estEntrepriseReelle(UUID entrepriseId) {
        return entrepriseId != null && !FERME.equals(entrepriseId) && !RACINE.equals(entrepriseId);
    }

    /** Execute l'action pour une entreprise donnee puis restaure le contexte precedent (imbrication sure). */
    public static <T> T executerPour(UUID entrepriseId, Supplier<T> action) {
        Objects.requireNonNull(entrepriseId, "entrepriseId");
        return executer(entrepriseId, action);
    }

    /** Execute l'action sans filtre d'entreprise puis restaure le contexte precedent. A reserver a l'authentification et a l'amorcage. */
    public static <T> T enModeRacine(Supplier<T> action) {
        return executer(RACINE, action);
    }

    private static <T> T executer(UUID entrepriseId, Supplier<T> action) {
        // verifie AVANT de toucher au contexte : la transaction ouverte resterait sur l'ancienne entreprise
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(MESSAGE_TRANSACTION_OUVERTE);
        }
        UUID precedente = COURANTE.get();
        COURANTE.set(entrepriseId);
        try {
            return action.get();
        } finally {
            definir(precedente);
        }
    }
}
