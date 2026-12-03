package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.CommissionLedgerUseCase;
import com.railcab.franchise.application.CommissionLedgerUseCase.PartReversal;
import com.railcab.franchise.application.CommissionSettlementUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.application.SaleJournalUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.SaleJournalProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.SaleRefusedException;

/** A refund of a posted sale: shared in proportion in the ledger, then given back in Wallet when the sale journal is on. */
class InternalLedgerReversalControllerTest {

    private static final String PATH = "/api/v1/franchise/internal/ledger/reversals";
    private static final String BODY = """
            {"tenantId":"org-a","eventId":"MATRIMONY:SALE:pay-1","refundEventId":"MATRIMONY:SALE_REVERSAL:refund-1",
             "vertical":"MATRIMONY","amount":{"code":"INR","value":500.00}}""";

    private final CommissionLedgerUseCase ledger = mock(CommissionLedgerUseCase.class);
    private final SaleJournalUseCase sales = mock(SaleJournalUseCase.class);

    private MockMvc mvc(boolean salesJournal) {
        return MockMvcBuilders.standaloneSetup(new InternalLedgerController(ledger, mock(FranchiseUseCase.class),
                mock(CommissionSettlementUseCase.class), sales, new SaleJournalProperties(salesJournal)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private static PartReversal reversal(boolean duplicate) {
        return new PartReversal(List.of(new LedgerEntry("r1", "org-a", "f1", "MATRIMONY:SALE_REVERSAL:refund-1", "MATRIMONY_SUBSCRIPTION",
                CommissionParty.PLATFORM, "PLATFORM", new BigDecimal("-500.00"), "INR", "plan-1", 1, Instant.parse("2026-11-09T10:00:00Z"),
                "e1")), duplicate);
    }

    @Test
    void theRefundIsSharedInTheLedgerAndGivenBackInWallet() throws Exception {
        when(ledger.reversePart(org.mockito.ArgumentMatchers.eq("org-a"), org.mockito.ArgumentMatchers.eq("MATRIMONY:SALE:pay-1"),
                org.mockito.ArgumentMatchers.eq("MATRIMONY:SALE_REVERSAL:refund-1"),
                org.mockito.ArgumentMatchers.argThat(a -> a != null && a.compareTo(new BigDecimal("500")) == 0), org.mockito.ArgumentMatchers.eq("INR")))
                .thenReturn(reversal(false));

        mvc(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.duplicate").value(false))
                .andExpect(jsonPath("$.responseObject.entries").value(1))
                .andExpect(jsonPath("$.responseObject.refunded.value").value(500.00))
                .andExpect(jsonPath("$.responseObject.wallet").value("SALE_REFUNDED"));

        verify(sales).refund("org-a", "MATRIMONY:SALE:pay-1", "MATRIMONY:SALE_REVERSAL:refund-1", "MATRIMONY");
    }

    @Test
    void withTheSaleJournalOffTheRefundStaysInTheLedger() throws Exception {
        when(ledger.reversePart(any(), any(), any(), any(), any())).thenReturn(reversal(true));

        mvc(false).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.duplicate").value(true))
                .andExpect(jsonPath("$.responseObject.wallet").value("LEDGER_ONLY"));

        verify(sales, never()).refund(any(), any(), any(), any());
    }

    @Test
    void anUnknownSaleIs404AndAWalletRefusalIs409() throws Exception {
        when(ledger.reversePart(any(), any(), any(), any(), any())).thenThrow(FranchiseException.notFound("No ledger entries"));
        mvc(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());

        org.mockito.Mockito.doReturn(reversal(false)).when(ledger).reversePart(any(), any(), any(), any(), any());
        doThrow(new SaleRefusedException("INSUFFICIENT_BALANCE", "spent")).when(sales).refund(any(), any(), any(), any());
        mvc(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict());
    }

    @Test
    void aRefundWithNoAmountIsRefused() throws Exception {
        mvc(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"org-a\",\"eventId\":\"e\",\"refundEventId\":\"r\",\"vertical\":\"MATRIMONY\"}"))
                .andExpect(status().isBadRequest());
        verify(ledger, never()).reversePart(any(), any(), any(), any(), any());
    }
}
