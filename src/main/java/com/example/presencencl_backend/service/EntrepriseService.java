package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.BootstrapProperties;
import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.entity.Entreprise;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.EntrepriseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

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

    /**
     * Code pays saisi : null s'il est absent ou vide, sinon le code ISO 3166-1 alpha-2 en majuscules
     * (espaces retires). Un code hors norme ou inconnu est refuse (400 PAYS_INVALIDE).
     */
    public static String validerPays(String saisi) {
        if (saisi == null || saisi.isBlank()) {
            return null;
        }
        String pays = saisi.trim().toUpperCase(Locale.ROOT);
        if (!FORMAT_PAYS.matcher(pays).matches() || !PAYS_ISO.contains(pays)) {
            throw new ApiException(CodeErreur.PAYS_INVALIDE);
        }
        return pays;
    }

    private static final Pattern FORMAT_PAYS = Pattern.compile("^[A-Z]{2}$");
    private static final Set<String> PAYS_ISO = Set.of(Locale.getISOCountries());
}
