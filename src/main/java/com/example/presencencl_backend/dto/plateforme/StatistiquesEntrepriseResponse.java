package com.example.presencencl_backend.dto.plateforme;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Activite quotidienne d'une entreprise pour la console plateforme : uniquement des compteurs, aucune donnee personnelle.
 * Les dates sont exprimees dans le fuseau de l'entreprise ; {@code jours} couvre chaque jour de {@code debut} a
 * {@code fin} inclus (les jours sans pointage valent 0).
 */
public record StatistiquesEntrepriseResponse(UUID entrepriseId, LocalDate debut, LocalDate fin, List<Jour> jours) {

    /**
     * @param pointages    nombre de pointages (entrees et sorties) du jour
     * @param presents     employes distincts ayant pointe une entree
     * @param attendus     employes actifs attendus (approximation, voir PlateformeStatistiquesService)
     * @param tauxPresence presents / attendus en pourcentage, arrondi au dixieme, plafonne a 100 (0 si personne n'est attendu)
     */
    public record Jour(LocalDate date, long pointages, long presents, long attendus, double tauxPresence) {
    }
}
