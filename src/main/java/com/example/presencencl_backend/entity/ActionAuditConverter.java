package com.example.presencencl_backend.entity;

import com.example.presencencl_backend.enumerate.ActionAudit;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Stocke l'action d'audit sous forme de texte.
 * <p>
 * Avec {@code @Enumerated}, Hibernate ajoute une contrainte SQL CHECK figee sur la liste des valeurs existantes,
 * que {@code ddl-auto=update} ne met jamais a jour : chaque nouvelle action (ajoutee a chaque module) serait refusee
 * par la base. Le convertisseur evite cette contrainte.
 */
@Converter
public class ActionAuditConverter implements AttributeConverter<ActionAudit, String> {

    @Override
    public String convertToDatabaseColumn(ActionAudit action) {
        return action == null ? null : action.name();
    }

    @Override
    public ActionAudit convertToEntityAttribute(String valeur) {
        return valeur == null ? null : ActionAudit.valueOf(valeur);
    }
}
