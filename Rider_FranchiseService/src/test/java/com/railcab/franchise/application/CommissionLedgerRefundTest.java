package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.application.CommissionLedgerUseCase.PartReversal;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;

/** A refund is stored under its own event id, every share in proportion, each entry naming the one it undoes; per organization. */
class CommissionLedgerRefundTest {

    private static final String SALE = "MATRIMONY:SALE:pay-1";
    private static final String REFUND = "MATRIMONY:SALE_REVERSAL:refund-1";
    private static final Instant NOW = Instant.parse("2026-11-09T10:00:00Z");

    private LedgerStore ledger;
    private CommissionLedgerService service;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerStore.class);
        service = new CommissionLedgerService(null, ledger, null, new TransactionTemplate(mock(PlatformTransactionManager.class)),
                Clock.fixed(NOW, ZoneOffset.UTC), null);
        when(ledger.append(any())).thenReturn(true);
    }

    private static LedgerEntry original(String id, CommissionParty party, String ref, String amount) {
        return new LedgerEntry(id, "org-a", "f1", SALE, "MATRIMONY_SUBSCRIPTION", party, ref, new BigDecimal(amount), "INR", "plan-1", 2,
                Instant.parse("2026-11-01T10:00:00Z"), null);
    }

    @Test
    void aPartRefundStoresANegativeEntryPerShareUnderTheRefundsOwnEventId() {
        when(ledger.originalsOfEvent("org-a", SALE)).thenReturn(List.of(original("e1", CommissionParty.PLATFORM, "PLATFORM", "700.00"),
                original("e2", CommissionParty.OWNER, "owner-1", "150.00"), original("e3", CommissionParty.TAX, "TAX", "150.00")));

        PartReversal reversal = service.reversePart("org-a", SALE, REFUND, new BigDecimal("500"), "INR");

        assertThat(reversal.duplicate()).isFalse();
        assertThat(reversal.entries()).extracting(LedgerEntry::amount)
                .containsExactly(new BigDecimal("-350.00"), new BigDecimal("-75.00"), new BigDecimal("-75.00"));
        assertThat(reversal.entries()).allSatisfy(e -> {
            assertThat(e.eventId()).isEqualTo(REFUND);
            assertThat(e.tenantId()).isEqualTo("org-a");
            assertThat(e.reversesEntryId()).startsWith("e");
            assertThat(e.planVersion()).isEqualTo(2);
        });
        assertThat(reversal.entries().get(1).partyRef()).isEqualTo("owner-1");
    }

    @Test
    void repeatingTheSameRefundStoresNothingNew() {
        LedgerEntry stored = original("r1", CommissionParty.PLATFORM, "PLATFORM", "-10.00");
        when(ledger.entriesOfEvent("org-a", REFUND)).thenReturn(List.of(stored));

        PartReversal reversal = service.reversePart("org-a", SALE, REFUND, new BigDecimal("10"), "INR");

        assertThat(reversal.duplicate()).isTrue();
        verify(ledger, never()).append(any());
    }

    @Test
    void earlierRefundsCountAgainstWhatIsLeft() {
        when(ledger.originalsOfEvent("org-a", SALE)).thenReturn(List.of(original("e1", CommissionParty.PLATFORM, "PLATFORM", "100.00")));
        LedgerEntry earlier = new LedgerEntry("r0", "org-a", "f1", "MATRIMONY:SALE_REVERSAL:refund-0", "MATRIMONY_SUBSCRIPTION",
                CommissionParty.PLATFORM, "PLATFORM", new BigDecimal("-80.00"), "INR", "plan-1", 2, NOW, "e1");
        when(ledger.reversalsOf(eq("org-a"), anyCollection())).thenReturn(List.of(earlier));

        assertThatThrownBy(() -> service.reversePart("org-a", SALE, REFUND, new BigDecimal("20.01"), "INR"))
                .isInstanceOf(FranchiseException.class);
        verify(ledger, never()).append(any());
    }

    @Test
    void anotherOrganizationsSaleIsNotFound() {
        when(ledger.originalsOfEvent("org-a", SALE)).thenReturn(List.of(original("e1", CommissionParty.PLATFORM, "PLATFORM", "100.00")));

        assertThatThrownBy(() -> service.reversePart("org-b", SALE, REFUND, new BigDecimal("10"), "INR"))
                .isInstanceOf(FranchiseException.class)
                .satisfies(e -> assertThat(((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        verify(ledger, never()).append(any());
    }

    @Test
    void aRefundInAnotherCurrencyOrUnderTheSalesOwnIdIsRefused() {
        when(ledger.originalsOfEvent("org-a", SALE)).thenReturn(List.of(original("e1", CommissionParty.PLATFORM, "PLATFORM", "100.00")));

        assertThatThrownBy(() -> service.reversePart("org-a", SALE, REFUND, new BigDecimal("10"), "USD"))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.reversePart("org-a", SALE, SALE, new BigDecimal("10"), "INR"))
                .isInstanceOf(FranchiseException.class);
    }
}
