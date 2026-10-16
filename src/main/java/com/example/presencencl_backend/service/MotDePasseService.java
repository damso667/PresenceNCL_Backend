package com.example.presencencl_backend.service;

import com.example.presencencl_backend.entity.Utilisateur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.enumerate.CodeErreur;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Hachage, verification, politique de robustesse et generation des mots de passe temporaires.
 */
@Service
public class MotDePasseService {

    public static final int LONGUEUR_MIN = 10;
    /** Limite de BCrypt : au-dela de 72 octets, la fin du mot de passe serait ignoree. */
    public static final int OCTETS_MAX = 72;

    private static final String MAJUSCULES = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String MINUSCULES = "abcdefghijkmnpqrstuvwxyz";
    private static final String CHIFFRES = "23456789";
    private static final int LONGUEUR_TEMPORAIRE = 12;
    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private final PasswordEncoder passwordEncoder;
    /** Hash factice : permet de garder un temps de reponse identique quand l'identifiant n'existe pas. */
    private final String hashFactice;

    public MotDePasseService(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.hashFactice = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public String hacher(String motDePasse) {
        return passwordEncoder.encode(motDePasse);
    }

    public boolean correspond(String motDePasse, String hash) {
        return passwordEncoder.matches(motDePasse, hash);
    }

    public void simulerVerification(String motDePasse) {
        passwordEncoder.matches(motDePasse, hashFactice);
    }

    /**
     * Au moins 10 caracteres, une minuscule, une majuscule, un chiffre, 72 octets maximum,
     * et ne doit contenir ni le matricule ni l'email de l'utilisateur.
     */
    public void verifierRobustesse(String motDePasse, Utilisateur utilisateur) {
        List<String> problemes = new ArrayList<>();
        if (motDePasse.length() < LONGUEUR_MIN) {
            problemes.add("au moins " + LONGUEUR_MIN + " caractères");
        }
        if (motDePasse.getBytes(StandardCharsets.UTF_8).length > OCTETS_MAX) {
            problemes.add("au plus " + OCTETS_MAX + " octets");
        }
        if (motDePasse.chars().noneMatch(Character::isLowerCase)) {
            problemes.add("une lettre minuscule");
        }
        if (motDePasse.chars().noneMatch(Character::isUpperCase)) {
            problemes.add("une lettre majuscule");
        }
        if (motDePasse.chars().noneMatch(Character::isDigit)) {
            problemes.add("un chiffre");
        }
        String minuscule = motDePasse.toLowerCase(Locale.ROOT);
        if (contientInfoPersonnelle(minuscule, utilisateur.getMatricule())
                || contientInfoPersonnelle(minuscule, utilisateur.getEmail().split("@")[0])) {
            problemes.add("ne pas contenir votre matricule ou votre email");
        }
        if (!problemes.isEmpty()) {
            throw new ApiException(CodeErreur.MOT_DE_PASSE_TROP_FAIBLE,
                    "Le mot de passe doit respecter : " + String.join(", ", problemes));
        }
    }

    /** Mot de passe temporaire lisible (sans caracteres ambigus comme 0/O ou 1/l). */
    public String genererTemporaire() {
        List<Character> caracteres = new ArrayList<>();
        caracteres.add(tirer(MAJUSCULES));
        caracteres.add(tirer(MINUSCULES));
        caracteres.add(tirer(CHIFFRES));
        String tous = MAJUSCULES + MINUSCULES + CHIFFRES;
        while (caracteres.size() < LONGUEUR_TEMPORAIRE) {
            caracteres.add(tirer(tous));
        }
        Collections.shuffle(caracteres, ALEATOIRE);
        StringBuilder sb = new StringBuilder();
        caracteres.forEach(sb::append);
        return sb.toString();
    }

    private static boolean contientInfoPersonnelle(String motDePasseMinuscule, String info) {
        if (info == null) {
            return false;
        }
        String valeur = info.toLowerCase(Locale.ROOT);
        return valeur.length() >= 3 && motDePasseMinuscule.contains(valeur);
    }

    private static char tirer(String alphabet) {
        return alphabet.charAt(ALEATOIRE.nextInt(alphabet.length()));
    }
}
