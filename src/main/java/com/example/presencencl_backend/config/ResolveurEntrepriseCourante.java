package com.example.presencencl_backend.config;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

import java.util.UUID;

/**
 * Indique a Hibernate l'entreprise de la session qui s'ouvre (filtre {@code @TenantId}).
 * Sans contexte : {@link ContexteEntreprise#FERME}, qui ne voit aucune donnee.
 */
public class ResolveurEntrepriseCourante implements CurrentTenantIdentifierResolver<UUID> {

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        return ContexteEntreprise.courante();
    }

    /** Pas de session « courante » Hibernate dans cette application (sessions gerees par Spring). */
    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }

    @Override
    public boolean isRoot(UUID entrepriseId) {
        return ContexteEntreprise.estRacine(entrepriseId);
    }
}
