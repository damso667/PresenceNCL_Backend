package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.LimitationConnexionProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite les echecs de connexion (IDENTIFIANTS_INVALIDES) par adresse IP et par identifiant, en memoire
 * (une seule instance Render ; les compteurs repartent de zero au redemarrage, ce qui est acceptable).
 * <p>
 * Fenetre fixe : le premier echec ouvre une fenetre de {@code fenetre} ; au-dela de {@code max} echecs dans la
 * fenetre, la cle est bloquee jusqu'a sa fin. Une connexion reussie remet a zero le compteur de l'identifiant
 * (pas celui de l'IP, partagee par plusieurs employes derriere le meme reseau).
 * <p>
 * Memoire bornee : quand la table est pleine, les fenetres terminees sont purgees ; si elle reste pleine, le nouvel
 * echec n'est pas compte (on laisse passer plutot que de bloquer tout le monde) et un avertissement est journalise.
 */
@Slf4j
@Component
public class LimiteurConnexion {

    private record Compteur(Instant debut, int echecs) {
    }

    private final LimitationConnexionProperties props;
    private final Clock horloge;
    private final ConcurrentHashMap<String, Compteur> compteurs = new ConcurrentHashMap<>();

    @Autowired
    public LimiteurConnexion(LimitationConnexionProperties props) {
        this(props, Clock.systemUTC());
    }

    /** Pour les tests : horloge imposee. */
    LimiteurConnexion(LimitationConnexionProperties props, Clock horloge) {
        this.props = props;
        this.horloge = horloge;
    }

    /** Vrai si l'IP ou l'identifiant a depasse son nombre d'echecs dans la fenetre courante. */
    public boolean estBloque(String adresseIp, String codeEntreprise, String identifiant) {
        if (!props.active()) {
            return false;
        }
        Instant maintenant = horloge.instant();
        return atteint(cleIp(adresseIp), props.maxEchecsParIp(), maintenant)
                || atteint(cleIdentifiant(codeEntreprise, identifiant), props.maxEchecsParIdentifiant(), maintenant);
    }

    /** A appeler apres un refus IDENTIFIANTS_INVALIDES uniquement. */
    public void enregistrerEchec(String adresseIp, String codeEntreprise, String identifiant) {
        if (!props.active()) {
            return;
        }
        Instant maintenant = horloge.instant();
        incrementer(cleIp(adresseIp), maintenant);
        incrementer(cleIdentifiant(codeEntreprise, identifiant), maintenant);
    }

    /** Connexion reussie : l'identifiant repart de zero. */
    public void enregistrerSucces(String codeEntreprise, String identifiant) {
        compteurs.remove(cleIdentifiant(codeEntreprise, identifiant));
    }

    static String cleIp(String adresseIp) {
        return "ip:" + (adresseIp == null ? "-" : adresseIp);
    }

    static String cleIdentifiant(String codeEntreprise, String identifiant) {
        String code = codeEntreprise == null || codeEntreprise.isBlank()
                ? "-"
                : codeEntreprise.trim().toUpperCase(Locale.ROOT);
        String valeur = identifiant == null ? "" : identifiant.trim().toLowerCase(Locale.ROOT);
        return "id:" + code + ":" + valeur;
    }

    int taille() {
        return compteurs.size();
    }

    private boolean atteint(String cle, int max, Instant maintenant) {
        Compteur compteur = compteurs.get(cle);
        return compteur != null && !expire(compteur, maintenant) && compteur.echecs() >= max;
    }

    private void incrementer(String cle, Instant maintenant) {
        if (!compteurs.containsKey(cle) && compteurs.size() >= props.maxEntrees()) {
            compteurs.values().removeIf(c -> expire(c, maintenant));
            if (compteurs.size() >= props.maxEntrees()) {
                log.warn("Limiteur de connexion plein ({} entrées) : échec non compté", compteurs.size());
                return;
            }
        }
        compteurs.compute(cle, (k, actuel) -> actuel == null || expire(actuel, maintenant)
                ? new Compteur(maintenant, 1)
                : new Compteur(actuel.debut(), actuel.echecs() + 1));
    }

    private boolean expire(Compteur compteur, Instant maintenant) {
        return !maintenant.isBefore(compteur.debut().plus(props.fenetre()));
    }
}
