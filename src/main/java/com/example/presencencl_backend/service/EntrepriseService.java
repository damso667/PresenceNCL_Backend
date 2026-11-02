package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.BootstrapProperties;
import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Acces a l'entreprise courante (celle de l'utilisateur authentifie) et a l'entreprise historique (amorcage).
 */
@Service
@RequiredArgsConstructor
public class EntrepriseService {

    private final EntrepriseRepository entrepriseRepository;
    private final BootstrapProperties bootstrapProperties;

    /** Entreprise du contexte courant. Echoue si aucun contexte d'entreprise n'est defini. */
    @Transactional(readOnly = true)
    public Entreprise courante() {
        return entrepriseRepository.findById(ContexteEntreprise.exiger())
                .orElseThrow(() -> new IllegalStateException("Entreprise courante introuvable"));
    }

    /** Entreprise creee au premier demarrage (code APP_ENTREPRISE_CODE), si elle existe. */
    @Transactional(readOnly = true)
    public Optional<Entreprise> historique() {
        return entrepriseRepository.findByCode(bootstrapProperties.codeEntreprise());
    }
}
