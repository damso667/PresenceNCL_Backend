package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.parametres.HoraireJourResponse;
import com.example.presencencl_backend.dto.parametres.ModificationHoraireRequest;
import com.example.presencencl_backend.dto.parametres.ModificationParametresRequest;
import com.example.presencencl_backend.dto.parametres.ParametresResponse;
import com.example.presencencl_backend.entity.HoraireJour;
import com.example.presencencl_backend.entity.ParametresEntreprise;
import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.enumerate.JourSemaine;
import com.example.presencencl_backend.enumerate.TypeJour;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.HoraireJourRepository;
import com.example.presencencl_backend.repository.ParametresEntrepriseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Parametres de l'entreprise (fuseau, tolerance de retard) et horaires de la semaine, communs a tous les employes.
 */
@Service
@RequiredArgsConstructor
public class ParametresService {

    private final ParametresEntrepriseRepository parametresRepository;
    private final HoraireJourRepository horaireJourRepository;
    private final AuditService auditService;

    // ------------------------------------------------------------------ lecture (utilisee par les autres modules)

    @Transactional(readOnly = true)
    public ParametresEntreprise parametres() {
        return parametresRepository.findById(ParametresEntreprise.ID_UNIQUE)
                .orElseThrow(() -> new IllegalStateException("Paramètres de l'entreprise non initialisés"));
    }

    @Transactional(readOnly = true)
    public HoraireJour horaire(JourSemaine jour) {
        return horaireJourRepository.findById(jour)
                .orElseThrow(() -> new IllegalStateException("Horaire non initialisé pour " + jour));
    }

    @Transactional(readOnly = true)
    public ZoneId fuseau() {
        return ZoneId.of(parametres().getFuseauHoraire());
    }

    /** Date et heure actuelles dans le fuseau de l'entreprise (jamais l'heure du serveur ou du telephone). */
    @Transactional(readOnly = true)
    public ZonedDateTime maintenant() {
        return ZonedDateTime.now(fuseau());
    }

    @Transactional(readOnly = true)
    public ParametresResponse consulter() {
        ParametresEntreprise p = parametres();
        List<HoraireJourResponse> semaine = horaireJourRepository.findAll().stream()
                .sorted(Comparator.comparing(HoraireJour::getJour))
                .map(HoraireJourResponse::depuis)
                .toList();

        ZonedDateTime maintenant = ZonedDateTime.now(ZoneId.of(p.getFuseauHoraire()));
        JourSemaine jour = JourSemaine.depuis(maintenant.getDayOfWeek());
        HoraireJourResponse horaireDuJour = semaine.stream().filter(h -> h.jour() == jour).findFirst().orElse(null);
        ParametresResponse.Aujourdhui aujourdhui = new ParametresResponse.Aujourdhui(
                maintenant.toLocalDate(), maintenant.toLocalTime().withSecond(0).withNano(0), jour, horaireDuJour);

        return new ParametresResponse(p.getNomEntreprise(), p.getFuseauHoraire(), p.getToleranceRetardMinutes(),
                semaine, aujourdhui);
    }

    // ------------------------------------------------------------------ modification (admin)

    @Transactional
    public ParametresResponse modifierParametres(UUID adminId, ModificationParametresRequest requete) {
        String fuseau = requete.fuseauHoraire().trim();
        try {
            ZoneId.of(fuseau);
        } catch (DateTimeException e) {
            throw new ApiException(CodeErreur.PARAMETRES_INVALIDES,
                    "Fuseau horaire inconnu : '" + fuseau + "' (pour le Cameroun : Africa/Douala)");
        }

        // la tolerance doit rester compatible avec l'heure limite d'arrivee de chaque jour
        List<String> problemes = new ArrayList<>();
        for (HoraireJour h : horaireJourRepository.findAll()) {
            if (h.getTypeJour() != TypeJour.REPOS) {
                verifierTolerance(problemes, h.getJour() + " : ", h.getHeureDebut(),
                        h.limiteArriveeEffective(), requete.toleranceRetardMinutes());
            }
        }
        if (!problemes.isEmpty()) {
            throw new ApiException(CodeErreur.PARAMETRES_INVALIDES, String.join(" ; ", problemes));
        }

        ParametresEntreprise p = parametres();
        List<String> changements = new ArrayList<>();
        appliquer(changements, "nomEntreprise", p.getNomEntreprise(), Normalisation.texte(requete.nomEntreprise()),
                p::setNomEntreprise);
        appliquer(changements, "fuseauHoraire", p.getFuseauHoraire(), fuseau, p::setFuseauHoraire);
        appliquer(changements, "toleranceRetardMinutes", p.getToleranceRetardMinutes(),
                requete.toleranceRetardMinutes(), p::setToleranceRetardMinutes);

        if (!changements.isEmpty()) {
            auditService.enregistrer(ActionAudit.PARAMETRES_MODIFIES, adminId, null, String.join(" ; ", changements));
        }
        return consulter();
    }

    @Transactional
    public HoraireJourResponse modifierHoraire(UUID adminId, JourSemaine jour, ModificationHoraireRequest requete) {
        boolean repos = requete.typeJour() == TypeJour.REPOS;
        LocalTime debut = repos ? null : minute(requete.heureDebut());
        LocalTime fin = repos ? null : minute(requete.heureFin());
        LocalTime pauseDebut = repos ? null : minute(requete.pauseDebut());
        LocalTime pauseFin = repos ? null : minute(requete.pauseFin());
        LocalTime limite = repos ? null : minute(requete.heureLimiteArrivee());

        if (!repos) {
            List<String> problemes = verifierHoraire(debut, fin, pauseDebut, pauseFin, limite,
                    parametres().getToleranceRetardMinutes());
            if (!problemes.isEmpty()) {
                throw new ApiException(CodeErreur.HORAIRE_INVALIDE, jour + " : " + String.join(" ; ", problemes));
            }
        }

        HoraireJour h = horaire(jour);
        List<String> changements = new ArrayList<>();
        appliquer(changements, "typeJour", h.getTypeJour(), requete.typeJour(), h::setTypeJour);
        appliquer(changements, "heureDebut", h.getHeureDebut(), debut, h::setHeureDebut);
        appliquer(changements, "heureFin", h.getHeureFin(), fin, h::setHeureFin);
        appliquer(changements, "pauseDebut", h.getPauseDebut(), pauseDebut, h::setPauseDebut);
        appliquer(changements, "pauseFin", h.getPauseFin(), pauseFin, h::setPauseFin);
        appliquer(changements, "heureLimiteArrivee", h.getHeureLimiteArrivee(), limite, h::setHeureLimiteArrivee);

        if (!changements.isEmpty()) {
            auditService.enregistrer(ActionAudit.HORAIRE_MODIFIE, adminId, null,
                    jour + " : " + String.join(" ; ", changements));
        }
        return HoraireJourResponse.depuis(h);
    }

    // ------------------------------------------------------------------ regles de coherence

    /**
     * Regles : heureDebut &lt; heureFin ; pause entierement comprise dans la journee ;
     * heureDebut &lt; heureLimiteArrivee &lt;= heureFin ; tolerance inferieure a la limite d'arrivee.
     */
    private static List<String> verifierHoraire(LocalTime debut, LocalTime fin, LocalTime pauseDebut,
                                                LocalTime pauseFin, LocalTime limite, int tolerance) {
        List<String> problemes = new ArrayList<>();
        if (debut == null) {
            problemes.add("heureDebut est obligatoire");
        }
        if (fin == null) {
            problemes.add("heureFin est obligatoire");
        }
        if (debut == null || fin == null) {
            return problemes;
        }
        if (!debut.isBefore(fin)) {
            problemes.add("heureDebut doit être avant heureFin");
            return problemes;
        }
        if ((pauseDebut == null) != (pauseFin == null)) {
            problemes.add("renseignez pauseDebut et pauseFin, ou aucune des deux");
        } else if (pauseDebut != null
                && !(debut.isBefore(pauseDebut) && pauseDebut.isBefore(pauseFin) && pauseFin.isBefore(fin))) {
            problemes.add("la pause doit être comprise dans la journée (heureDebut < pauseDebut < pauseFin < heureFin)");
        }
        if (limite != null && !(debut.isBefore(limite) && !limite.isAfter(fin))) {
            problemes.add("heureLimiteArrivee doit être après heureDebut et au plus tard à heureFin");
        }
        verifierTolerance(problemes, "", debut, limite != null ? limite : fin, tolerance);
        return problemes;
    }

    private static void verifierTolerance(List<String> problemes, String prefixe, LocalTime debut,
                                          LocalTime limiteEffective, int tolerance) {
        if (debut == null || limiteEffective == null) {
            return;
        }
        int finTolerance = debut.toSecondOfDay() / 60 + tolerance;
        if (finTolerance >= limiteEffective.toSecondOfDay() / 60) {
            problemes.add(prefixe + "la tolérance de " + tolerance + " min dépasse l'heure limite d'arrivée ("
                    + limiteEffective + ")");
        }
    }

    /** Les horaires se gerent a la minute : les secondes sont ignorees. */
    private static LocalTime minute(LocalTime heure) {
        return heure == null ? null : heure.withSecond(0).withNano(0);
    }

    private static <T> void appliquer(List<String> changements, String champ, T avant, T apres, Consumer<T> modification) {
        if (!Objects.equals(avant, apres)) {
            changements.add(champ + " : " + (avant == null ? "(vide)" : avant) + " → " + (apres == null ? "(vide)" : apres));
            modification.accept(apres);
        }
    }
}
