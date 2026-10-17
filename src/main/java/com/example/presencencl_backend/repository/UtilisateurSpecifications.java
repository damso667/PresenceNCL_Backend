package com.example.presencencl_backend.repository;

import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.enumerate.Role;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Filtres dynamiques de la recherche d'employes.
 */
public final class UtilisateurSpecifications {

    private static final List<String> CHAMPS_TEXTE =
            List.of("nom", "prenom", "email", "matricule", "telephone", "poste", "departement");
    private static final char ECHAPPEMENT = '\\';

    private UtilisateurSpecifications() {
    }

    /**
     * @param texte       mots recherches : chaque mot doit apparaitre dans au moins un champ ("paul ngono")
     * @param role        filtre exact (optionnel)
     * @param actif       filtre exact (optionnel)
     * @param departement filtre exact, sans tenir compte de la casse (optionnel)
     */
    public static Specification<Utilisateur> rechercher(String texte, Role role, Boolean actif, String departement) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (texte != null && !texte.isBlank()) {
                for (String mot : texte.trim().toLowerCase(Locale.ROOT).split("\\s+")) {
                    conditions.add(contientDansUnChamp(root, cb, mot));
                }
            }
            if (role != null) {
                conditions.add(cb.equal(root.get("role"), role));
            }
            if (actif != null) {
                conditions.add(cb.equal(root.get("actif"), actif));
            }
            if (departement != null && !departement.isBlank()) {
                conditions.add(cb.equal(cb.lower(root.get("departement")), departement.trim().toLowerCase(Locale.ROOT)));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static Predicate contientDansUnChamp(Root<Utilisateur> root, CriteriaBuilder cb, String mot) {
        String motif = "%" + echapper(mot) + "%";
        Predicate[] alternatives = CHAMPS_TEXTE.stream()
                .map(champ -> cb.like(cb.lower(root.get(champ)), motif, ECHAPPEMENT))
                .toArray(Predicate[]::new);
        return cb.or(alternatives);
    }

    /** Les caracteres % et _ saisis par l'utilisateur sont cherches tels quels (pas comme jokers SQL). */
    private static String echapper(String valeur) {
        return valeur.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
