package com.example.presencencl_backend.enumerate;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chaque action d'audit hors console plateforme appartient a exactement une categorie du journal de l'entreprise :
 * une nouvelle valeur d'ActionAudit non classee fait echouer ce test (sinon elle disparaitrait du journal admin).
 */
class CategorieJournalTest {

    @Test
    void chaqueActionHorsPlateformeAppartientAExactementUneCategorie() {
        List<String> fautives = new ArrayList<>();
        for (ActionAudit action : ActionAudit.values()) {
            long categories = Arrays.stream(CategorieJournal.values())
                    .filter(c -> c.actions().contains(action))
                    .count();
            long attendu = CategorieJournal.estActionPlateforme(action) ? 0 : 1;
            if (categories != attendu) {
                fautives.add(action + " : " + categories + " catégorie(s), attendu " + attendu);
            }
        }
        assertThat(fautives).as("Classer chaque ActionAudit dans CategorieJournal").isEmpty();
    }

    @Test
    void lesActionsPlateformeSontExcluesDuJournalDeLEntreprise() {
        assertThat(CategorieJournal.actionsVisibles())
                .noneMatch(CategorieJournal::estActionPlateforme)
                .contains(ActionAudit.CONNEXION_REUSSIE, ActionAudit.ENTREPRISE_SUSPENDUE, ActionAudit.QR_BORNE_EMIS);
        assertThat(CategorieJournal.de(ActionAudit.PLATEFORME_CONNEXION_REUSSIE)).isEmpty();
        assertThat(CategorieJournal.de(ActionAudit.POINTAGE_REFUSE)).contains(CategorieJournal.POINTAGES);
        assertThat(CategorieJournal.de(ActionAudit.CONGE_ACCORDE)).contains(CategorieJournal.CONGES);
        assertThat(CategorieJournal.de(ActionAudit.JOURS_FERIES_GENERES)).contains(CategorieJournal.CALENDRIER);
    }
}
