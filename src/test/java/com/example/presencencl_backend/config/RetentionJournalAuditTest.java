package com.example.presencencl_backend.config;

import com.example.presencencl_backend.enumerate.ActionAudit;
import com.example.presencencl_backend.repository.JournalAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.support.CronExpression;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Retention du journal d'audit (sans base ni Spring) : seuils de date, lots, et une erreur qui n'empeche ni l'autre
 * purge ni le passage suivant.
 */
class RetentionJournalAuditTest {

    private static final Instant MAINTENANT = Instant.parse("2026-11-04T02:30:00Z");

    private final JournalAuditRepository journal = mock(JournalAuditRepository.class);
    private final RetentionJournalAudit retention =
            new RetentionJournalAudit(journal, 365, Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    @Test
    void lesSeuilsSontSeptJoursPourLesQrEtLaRetentionPourLeReste() {
        when(journal.idsPurgeActionAnterieursA(any(), any(), any())).thenReturn(List.of(1L, 2L));
        when(journal.idsPurgeAnterieursA(any(), any())).thenReturn(List.of(3L));
        when(journal.supprimerPurgeParIds(anyCollection())).thenAnswer(appel -> appel.<List<Long>>getArgument(0).size());

        long supprimees = retention.purger();

        assertThat(supprimees).isEqualTo(3);
        verify(journal).idsPurgeActionAnterieursA(eq(ActionAudit.QR_BORNE_EMIS),
                eq(Instant.parse("2026-10-28T02:30:00Z")), lot());
        verify(journal).idsPurgeAnterieursA(eq(Instant.parse("2025-11-04T02:30:00Z")), lot());
        verify(journal).supprimerPurgeParIds(List.of(1L, 2L));
        verify(journal).supprimerPurgeParIds(List.of(3L));
    }

    @Test
    void laRetentionEstConfigurable() {
        RetentionJournalAudit courte = new RetentionJournalAudit(journal, 30, Clock.fixed(MAINTENANT, ZoneOffset.UTC));
        when(journal.idsPurgeActionAnterieursA(any(), any(), any())).thenReturn(List.of());
        when(journal.idsPurgeAnterieursA(any(), any())).thenReturn(List.of());

        assertThat(courte.purger()).isZero();

        verify(journal).idsPurgeAnterieursA(eq(Instant.parse("2026-10-05T02:30:00Z")), any());
        verify(journal, never()).supprimerPurgeParIds(anyCollection());
    }

    @Test
    void uneRetentionNulleOuNegativeEstRefusee() {
        assertThatThrownBy(() -> new RetentionJournalAudit(journal, 0, Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void laSuppressionSeFaitParLotsJusquAEpuisement() {
        List<Long> plein = LongStream.rangeClosed(1, RetentionJournalAudit.TAILLE_LOT).boxed().toList();
        when(journal.idsPurgeActionAnterieursA(any(), any(), any())).thenReturn(plein, plein, List.of(7L));
        when(journal.idsPurgeAnterieursA(any(), any())).thenReturn(List.of());
        when(journal.supprimerPurgeParIds(anyCollection())).thenAnswer(appel -> appel.<List<Long>>getArgument(0).size());

        assertThat(retention.purger()).isEqualTo(2L * RetentionJournalAudit.TAILLE_LOT + 1);

        verify(journal, times(3)).idsPurgeActionAnterieursA(any(), any(), any());
        verify(journal, times(3)).supprimerPurgeParIds(anyCollection());
    }

    @Test
    void lesLotsSontPlafonnesParPassage() {
        List<Long> plein = LongStream.rangeClosed(1, RetentionJournalAudit.TAILLE_LOT).boxed().toList();
        when(journal.idsPurgeActionAnterieursA(any(), any(), any())).thenReturn(plein);
        when(journal.idsPurgeAnterieursA(any(), any())).thenReturn(List.of());
        when(journal.supprimerPurgeParIds(anyCollection())).thenReturn(RetentionJournalAudit.TAILLE_LOT);

        retention.purger();

        verify(journal, times(RetentionJournalAudit.MAX_LOTS)).supprimerPurgeParIds(anyCollection());
    }

    @Test
    void uneErreurNEmpecheNiLAutrePurgeNiLePassageSuivant() {
        when(journal.idsPurgeActionAnterieursA(any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("base indisponible"))
                .thenReturn(List.of(1L));
        when(journal.idsPurgeAnterieursA(any(), any())).thenReturn(List.of(2L), List.of());
        when(journal.supprimerPurgeParIds(anyCollection())).thenAnswer(appel -> appel.<List<Long>>getArgument(0).size());

        // premier passage : la purge des QR echoue, la retention generale a quand meme lieu, sans exception
        assertThat(retention.purger()).isEqualTo(1);
        verify(journal).supprimerPurgeParIds(List.of(2L));

        // passage suivant : tout refonctionne
        assertThat(retention.purger()).isEqualTo(1);
        verify(journal).supprimerPurgeParIds(List.of(1L));
    }

    @Test
    void laPlanificationEstQuotidienneA2h30Utc() {
        ZonedDateTime suivante = CronExpression.parse(RetentionJournalAudit.PLANIFICATION)
                .next(ZonedDateTime.parse("2026-11-04T02:31:00Z"));
        assertThat(suivante).isEqualTo(ZonedDateTime.parse("2026-11-05T02:30:00Z"));
    }

    private static Pageable lot() {
        return argThat(p -> p.getPageNumber() == 0 && p.getPageSize() == RetentionJournalAudit.TAILLE_LOT);
    }
}
