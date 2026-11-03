package com.example.presencencl_backend.dto.auth;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Validation et normalisation du code entreprise saisi a la connexion (sans Spring).
 */
class ConnexionRequestTest {

    private static ValidatorFactory fabrique;
    private static Validator validateur;

    @BeforeAll
    static void creer() {
        fabrique = Validation.buildDefaultValidatorFactory();
        validateur = fabrique.getValidator();
    }

    @AfterAll
    static void fermer() {
        fabrique.close();
    }

    @Test
    void codesAcceptes() {
        for (String code : new String[]{null, "", "NCL", "ncl", " ncl ", "\tNCL-2\t", "A1-B2"}) {
            assertThat(validateur.validate(requete(code))).as("code « %s »", code).isEmpty();
        }
    }

    @Test
    void codesRefuses() {
        for (String code : new String[]{"N CL", "ncl;", "NCL'--", "s\\s", "NCL_1", "A".repeat(31)}) {
            assertThat(validateur.validate(requete(code))).as("code « %s »", code).isNotEmpty();
        }
    }

    @Test
    void normalisation() {
        assertThat(requete(" ncl-2 ").codeEntrepriseNormalise()).isEqualTo("NCL-2");
        assertThat(requete("   ").codeEntrepriseNormalise()).isNull();
        assertThat(requete(null).codeEntrepriseNormalise()).isNull();
    }

    private static ConnexionRequest requete(String code) {
        return new ConnexionRequest("jean@ncl.cm", "MotDePasse-1", null, code);
    }
}
