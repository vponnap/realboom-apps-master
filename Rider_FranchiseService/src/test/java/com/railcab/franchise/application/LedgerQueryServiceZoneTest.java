package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.LedgerStore;

/** The from and to days of a ledger filter are days in the business zone, so a day picked in India covers India's day. */
class LedgerQueryServiceZoneTest {

    private static LedgerStore.Filter filterFor(LedgerQueryService service, LedgerStore ledger, LocalDate from, LocalDate to) {
        service.entries("org-a", new LedgerQueryUseCase.Query("f1", null, null, null, from, to), new Paging.Query(0, 20));
        ArgumentCaptor<LedgerStore.Filter> captor = ArgumentCaptor.forClass(LedgerStore.Filter.class);
        verify(ledger).search(eq("org-a"), captor.capture(), any());
        return captor.getValue();
    }

    @Test
    void aDayInIndiaStartsAt1830UtcTheDayBeforeAndEndsAtTheNextLocalMidnight() {
        LedgerStore ledger = mock(LedgerStore.class);
        LedgerQueryService service = new LedgerQueryService(ledger, Clock.system(ZoneId.of("Asia/Kolkata")));

        LedgerStore.Filter filter = filterFor(service, ledger, LocalDate.parse("2026-11-07"), LocalDate.parse("2026-11-07"));

        assertThat(filter.from()).isEqualTo(Instant.parse("2026-11-06T18:30:00Z"));
        assertThat(filter.to()).isEqualTo(Instant.parse("2026-11-07T18:30:00Z"));
    }

    @Test
    void withoutAClockTheDaysAreUtcDaysAsBefore() {
        LedgerStore ledger = mock(LedgerStore.class);
        LedgerQueryService service = new LedgerQueryService(ledger);

        LedgerStore.Filter filter = filterFor(service, ledger, LocalDate.parse("2026-11-07"), LocalDate.parse("2026-11-07"));

        assertThat(filter.from()).isEqualTo(Instant.parse("2026-11-07T00:00:00Z"));
        assertThat(filter.to()).isEqualTo(Instant.parse("2026-11-08T00:00:00Z"));
    }

    @Test
    void anOpenEndedFilterHasNoBoundOnThatSide() {
        LedgerStore ledger = mock(LedgerStore.class);
        LedgerQueryService service = new LedgerQueryService(ledger, Clock.system(ZoneId.of("Asia/Kolkata")));

        LedgerStore.Filter filter = filterFor(service, ledger, null, LocalDate.parse("2026-11-07"));

        assertThat(filter.from()).isNull();
        assertThat(filter.to()).isEqualTo(Instant.parse("2026-11-07T18:30:00Z"));
    }
}
