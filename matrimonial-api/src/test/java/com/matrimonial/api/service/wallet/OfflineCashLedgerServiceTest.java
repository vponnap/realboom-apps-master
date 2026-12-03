package com.matrimonial.api.service.wallet;

import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.exception.WalletUnavailableException;
import com.matrimonial.api.service.sales.MatrimonySalesJournalService;
import com.matrimonial.api.util.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** One collection, one journal: the OFFLINE sale replaces the old OFFLINE_COLLECTION only when it owns the collection. */
class OfflineCashLedgerServiceTest {

    private static final Money FEE = Money.of(new BigDecimal("500.00"), "INR");

    private WalletClient wallet;
    private MatrimonySalesJournalService salesJournal;
    private OfflineCashLedgerService service;

    @BeforeEach
    void setUp() {
        wallet = mock(WalletClient.class);
        salesJournal = mock(MatrimonySalesJournalService.class);
        service = new OfflineCashLedgerService(wallet, new WalletProperties(), salesJournal);
    }

    @Test
    void withTheSwitchOffTheCollectionIsPostedExactlyAsBefore() {
        when(salesJournal.recordOfflineSale("agent-9", "p1", FEE)).thenReturn(false);

        service.recordCollection("agent-9", "p1", FEE, "CASH collected by agent-9");

        verify(wallet).recordOfflineCollection("agent-9", FEE, "CASH collected by agent-9", "MATRIMONY_ONBOARDING_FEE", "p1",
                "MATRIMONY:OFFLINE_COLLECTION:p1");
    }

    @Test
    void aCollectionOwnedByAnOfflineSaleNeverAlsoPostsTheOldJournal() {
        when(salesJournal.recordOfflineSale("agent-9", "p1", FEE)).thenReturn(true);

        service.recordCollection("agent-9", "p1", FEE, "CASH collected by agent-9");

        verify(wallet, never()).recordOfflineCollection(anyString(), any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aWalletFailureOnTheOldPathIsOnlyLogged() {
        when(wallet.recordOfflineCollection(anyString(), any(), anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new WalletUnavailableException("down", null));

        assertThatCode(() -> service.recordCollection("agent-9", "p1", FEE, "note")).doesNotThrowAnyException();
    }

    @Test
    void tellsWhetherTheCollectionWasBookedAsASale() {
        when(salesJournal.hasOfflineSale("p1")).thenReturn(true);

        assertThat(service.postedAsSale("p1")).isTrue();
        assertThat(service.postedAsSale("p2")).isFalse();
    }
}
