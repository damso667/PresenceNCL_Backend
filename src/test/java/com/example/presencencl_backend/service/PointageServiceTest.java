package com.example.presencencl_backend.service;

import com.example.presencencl_backend.config.ContexteEntreprise;
import com.example.presencencl_backend.dto.pointage.PointageRequest;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import com.example.presencencl_backend.repository.ConvocationRepository;
import com.example.presencencl_backend.repository.PointageRepository;
import com.example.presencencl_backend.repository.UtilisateurRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Defense en profondeur : meme si l'appelant oubliait la verification hors transaction, un QR d'une autre
 * entreprise est refuse avant toute lecture (idempotence comprise). Sans base de donnees, sans Spring.
 */
class PointageServiceTest {

    private static final UUID ENTREPRISE_A = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ENTREPRISE_B = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID EMPLOYE = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final PointageRepository pointageRepository = mock(PointageRepository.class);
    private final ConvocationRepository convocationRepository = mock(ConvocationRepository.class);
    private final UtilisateurRepository utilisateurRepository = mock(UtilisateurRepository.class);
    private final ParametresService parametresService = mock(ParametresService.class);
    private final RegleHoraireService regleHoraireService = mock(RegleHoraireService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final PointageService service = new PointageService(pointageRepository, convocationRepository,
            utilisateurRepository, parametresService, regleHoraireService, auditService);

    @AfterEach
    void nettoyer() {
        ContexteEntreprise.vider();
    }

    @Test
    void qrDUneAutreEntrepriseEstRefuseAvantTouteLecture() {
        BorneService.QrVerifie qrDeB = new BorneService.QrVerifie("jti-b", ENTREPRISE_B, UUID.randomUUID());
        PointageRequest requete = new PointageRequest("qr-de-b", UUID.randomUUID());

        assertThatThrownBy(() -> ContexteEntreprise.executerPour(ENTREPRISE_A,
                () -> service.pointer(EMPLOYE, qrDeB, requete)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo(CodeErreur.QR_INVALIDE));

        verifyNoInteractions(pointageRepository, convocationRepository, utilisateurRepository,
                parametresService, regleHoraireService, auditService);
    }

    @Test
    void sansQrVerifieAucunPointage() {
        PointageRequest requete = new PointageRequest("qr", UUID.randomUUID());

        assertThatThrownBy(() -> ContexteEntreprise.executerPour(ENTREPRISE_A,
                () -> service.pointer(EMPLOYE, null, requete)))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(pointageRepository, utilisateurRepository);
    }
}
