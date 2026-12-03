package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.CommissionLedgerUseCase;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CommissionLedgerUseCase.Posting;
import com.railcab.franchise.application.CommissionSettlementUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.commission.CommissionBreakdown;
import com.railcab.franchise.domain.commission.CommissionParty;

/** Other services book an event to the ledger here: the owner comes from the franchise, a repeated event stores nothing twice. */
class InternalLedgerControllerTest {

    private final CommissionLedgerUseCase ledger = mock(CommissionLedgerUseCase.class);
    private final FranchiseUseCase franchises = mock(FranchiseUseCase.class);
    private final CommissionSettlementUseCase settlement = mock(CommissionSettlementUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalLedgerController(ledger, franchises, settlement))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    private static final String PATH = "/api/v1/franchise/internal/ledger/postings";
    private static final String BODY = """
            {"tenantId":"org-a","franchiseId":"f1","eventId":"MARRIAGE_CONFIRMED:p1","eventType":"MARRIAGE_CONFIRMED","vertical":"MATRIMONY",
             "gross":{"code":"inr","value":5000.00},"occurredOn":"2026-11-03","agentUserId":" agent-1 "}""";

    private static FranchiseView franchise() {
        return FranchiseView.of("f1", "RBM-00001", "RBM-00001", "owner-1", "ACTIVE", List.of(new ApplicationView("MATRIMONY", 5, 0, BigDecimal.TEN, "INR")));
    }

    private static Posting posting(boolean duplicate, int entries) {
        return new Posting(new CommissionBreakdown(new BigDecimal("5000.00"), new BigDecimal("4237.29"), new BigDecimal("762.71"), List.of()),
                duplicate ? List.of() : java.util.Collections.nCopies(entries, null), duplicate);
    }

    private void walletCredit(CommissionSettlementUseCase.Status status, int credited, int unresolved) {
        when(settlement.settle(any(), any(), any(), any())).thenReturn(new CommissionSettlementUseCase.Result(status, credited, unresolved));
    }

    @Test
    void postsTheEventWithTheOwnerFromTheFranchiseAndTheAgentFromTheCaller() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenReturn(posting(false, 3));
        walletCredit(CommissionSettlementUseCase.Status.DISABLED, 0, 0);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.duplicate").value(false)).andExpect(jsonPath("$.responseObject.entries").value(3))
                .andExpect(jsonPath("$.responseObject.gst.code").value("INR"))
                .andExpect(jsonPath("$.responseObject.gst.value").value(762.71))
                .andExpect(jsonPath("$.responseObject.wallet").value("DISABLED"));

        ArgumentCaptor<PostCommand> command = ArgumentCaptor.forClass(PostCommand.class);
        verify(ledger).post(command.capture());
        assertThat(command.getValue().tenantId()).isEqualTo("org-a");
        assertThat(command.getValue().franchiseId()).isEqualTo("f1");
        assertThat(command.getValue().eventId()).isEqualTo("MARRIAGE_CONFIRMED:p1");
        assertThat(command.getValue().currency()).isEqualTo("INR");
        assertThat(command.getValue().gross()).isEqualByComparingTo("5000.00");
        Map<CommissionParty, String> refs = command.getValue().partyRefs();
        assertThat(refs).containsEntry(CommissionParty.OWNER, "owner-1").containsEntry(CommissionParty.AGENT, "agent-1")
                .doesNotContainKey(CommissionParty.REFERRER);
    }

    @Test
    void creditsTheWalletAfterTheLedgerAndReportsWhatHappened() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenReturn(posting(false, 3));
        walletCredit(CommissionSettlementUseCase.Status.CREDITED, 2, 1);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("CREDITED")).andExpect(jsonPath("$.responseObject.walletCredited").value(2))
                .andExpect(jsonPath("$.responseObject.walletUnresolved").value(1));
        verify(settlement).settle("org-a", "f1", "MARRIAGE_CONFIRMED:p1", "MATRIMONY");
    }

    @Test
    void aDuplicateEventIsStillOfferedToTheWalletSoACreditThatFailedBeforeCanFinish() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenReturn(posting(true, 0));
        walletCredit(CommissionSettlementUseCase.Status.CREDITED, 2, 0);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.duplicate").value(true)).andExpect(jsonPath("$.responseObject.wallet").value("CREDITED"));
    }

    @Test
    void aWalletThatCannotBeReachedFailsTheCallSoTheCallerRetries() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenReturn(posting(false, 3));
        when(settlement.settle(any(), any(), any(), any())).thenThrow(new com.railcab.resilient.DownstreamUnavailableException("wallet-service",
                com.railcab.resilient.DownstreamUnavailableException.Reason.FAILED, null));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void aRepeatedEventIsAnsweredAsADuplicateWithNothingStored() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenReturn(posting(true, 0));
        walletCredit(CommissionSettlementUseCase.Status.DISABLED, 0, 0);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.duplicate").value(true)).andExpect(jsonPath("$.responseObject.entries").value(0));
    }

    @Test
    void aFranchiseOfAnotherOrganizationIsNotFoundAndNothingIsPosted() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.empty());

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());
        verify(ledger, never()).post(any());
    }

    @Test
    void aMissingPlanIsReportedAsNotFound() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenThrow(FranchiseException.notFound("No commission plan for MATRIMONY on 2026-11-03"));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());
    }

    @Test
    void anInvalidRequestIsRefusedBeforeAnythingIsLookedUp() throws Exception {
        String noAmount = BODY.replace("\"value\":5000.00", "\"value\":0");
        String badCurrency = BODY.replace("\"inr\"", "\"rupees\"");
        String tooManyDecimals = BODY.replace("5000.00", "5000.001");
        String noTenant = BODY.replace("\"tenantId\":\"org-a\",", "");

        for (String body : List.of(noAmount, badCurrency, tooManyDecimals, noTenant)) {
            mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verify(franchises, never()).byId(any(), any());
        verify(ledger, never()).post(any());
    }

    private static final String COMPANY_RUN_BODY = """
            {"tenantId":"org-a","eventId":"ride-completed:r1","eventType":"RIDE_COMPLETED","vertical":"BIKE_TAXI",
             "gross":"200.00","currency":"INR","occurredOn":"2026-11-08","providerUserId":" driver-7 ","cityCode":"HYD"}""";

    @Test
    void aSaleWithNoFranchiseIsCompanyRunAndNothingGoesToWallets() throws Exception {
        when(ledger.post(any())).thenReturn(posting(false, 2));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(COMPANY_RUN_BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.entries").value(2))
                .andExpect(jsonPath("$.responseObject.wallet").value("ORGANIZATION_SALE"));

        ArgumentCaptor<PostCommand> command = ArgumentCaptor.forClass(PostCommand.class);
        verify(ledger).post(command.capture());
        assertThat(command.getValue().franchiseId()).isNull();
        assertThat(command.getValue().cityCode()).isEqualTo("HYD");
        assertThat(command.getValue().partyRefs()).containsEntry(CommissionParty.PROVIDER, "driver-7")
                .doesNotContainKey(CommissionParty.OWNER);
        verify(franchises, never()).byId(any(), any());
        verify(settlement, never()).settle(any(), any(), any(), any());
    }

    private final com.railcab.franchise.application.SaleJournalUseCase sales = mock(com.railcab.franchise.application.SaleJournalUseCase.class);

    private MockMvc withSalesJournal(boolean on) {
        return MockMvcBuilders.standaloneSetup(new InternalLedgerController(ledger, franchises, settlement, sales,
                new com.railcab.franchise.config.SaleJournalProperties(on))).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private static String paidRide(String payment) {
        return """
                {"tenantId":"org-a","eventId":"ride-completed:r1","eventType":"RIDE_COMPLETED","vertical":"BESTRIDE",
                 "gross":"200.00","currency":"INR","occurredOn":"2026-11-08","providerUserId":"drv-1",%s}""".formatted(payment);
    }

    @Test
    void aPaidSaleIsBookedAsOneWalletJournalInsteadOfThePeopleOnlyCredit() throws Exception {
        when(ledger.post(any())).thenReturn(posting(false, 2));
        when(sales.book(any(), any(), any(), any(), any(), any())).thenReturn(com.railcab.franchise.application.SaleJournalUseCase.Outcome.BOOKED);

        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"WALLET\",\"payerUserId\":\" rider-1 \"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALE_BOOKED"));

        verify(sales).book("org-a", "ride-completed:r1", "BESTRIDE", "RIDE_COMPLETED",
                com.railcab.franchise.domain.commission.WalletPosting.SaleSource.WALLET, "rider-1");
        verify(settlement, never()).settle(any(), any(), any(), any());
    }

    @Test
    void aDirectCollectionsChannelIsPassedThroughToTheJournal() throws Exception {
        when(ledger.post(any())).thenReturn(posting(false, 2));
        when(sales.book(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(com.railcab.franchise.application.SaleJournalUseCase.Outcome.BOOKED);

        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"CASH\",\"channel\":\"UPI\"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALE_BOOKED"));

        verify(sales).book("org-a", "ride-completed:r1", "BESTRIDE", "RIDE_COMPLETED",
                com.railcab.franchise.domain.commission.WalletPosting.SaleSource.CASH, null, "UPI");
    }

    @Test
    void anUnknownChannelIsRefused() throws Exception {
        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"CASH\",\"channel\":\"CHEQUE\"}")))
                .andExpect(status().isBadRequest());
        verify(sales, never()).book(any(), any(), any(), any(), any(), any(), any());
        verify(ledger, never()).post(any());
    }

    @Test
    void withoutPaymentTheSaleIsCreditedAsBeforeWhetherTheJournalIsOnOrOff() throws Exception {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(franchise()));
        when(ledger.post(any())).thenReturn(posting(false, 3));
        walletCredit(CommissionSettlementUseCase.Status.CREDITED, 1, 0);

        withSalesJournal(false).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.wallet").value("CREDITED"));
        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.wallet").value("CREDITED"));
        verify(sales, never()).book(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aPaidFranchiseSaleWithTheJournalOffIsRefusedAndNothingIsStoredOrCredited() throws Exception {
        String paidFranchiseSale = BODY.replace("\"agentUserId\"", "\"payment\":{\"source\":\"GATEWAY\"},\"agentUserId\"");

        withSalesJournal(false).perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(paidFranchiseSale))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALES_JOURNAL_DISABLED"))
                .andExpect(jsonPath("$.responseObject.entries").value(0))
                .andExpect(jsonPath("$.responseObject.duplicate").value(false))
                .andExpect(jsonPath("$.responseObject.gst.code").value("INR"))
                .andExpect(jsonPath("$.responseObject.gst.value").value(0));
        verify(ledger, never()).post(any());
        verify(settlement, never()).settle(any(), any(), any(), any());
        verify(sales, never()).book(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aPaidCompanyRunWalletRideWithTheJournalOffIsNotAnOrganizationSale() throws Exception {
        withSalesJournal(false).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"WALLET\",\"payerUserId\":\"rider-1\"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALES_JOURNAL_DISABLED"));
        // the legacy constructor has no journal either
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"WALLET\",\"payerUserId\":\"rider-1\"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALES_JOURNAL_DISABLED"));
        verify(ledger, never()).post(any());
        verify(settlement, never()).settle(any(), any(), any(), any());
    }

    @Test
    void anIncompletePaymentIsStillABadRequestWhenTheJournalIsOff() throws Exception {
        withSalesJournal(false).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                .content(paidRide("\"payment\":{\"source\":\"WALLET\"}"))).andExpect(status().isBadRequest());
        verify(ledger, never()).post(any());
    }

    @Test
    void aPaidSaleWhoseJournalWasReversedIsAnsweredSaleReversed() throws Exception {
        when(ledger.post(any())).thenReturn(posting(true, 0));
        when(sales.book(any(), any(), any(), any(), any(), any()))
                .thenReturn(com.railcab.franchise.application.SaleJournalUseCase.Outcome.REVERSED);

        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"WALLET\",\"payerUserId\":\"rider-1\"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALE_REVERSED"));
    }

    @Test
    void aPaidSaleQueuedWhileWalletIsDownIsAnsweredSaleQueuedNotBooked() throws Exception {
        when(ledger.post(any())).thenReturn(posting(false, 3));
        when(sales.book(any(), any(), any(), any(), any(), any()))
                .thenReturn(com.railcab.franchise.application.SaleJournalUseCase.Outcome.QUEUED);

        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"WALLET\",\"payerUserId\":\"rider-1\"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("SALE_QUEUED"));
    }

    @Test
    void aWalletSaleNeedsItsPayerAndACashSaleItsProvider() throws Exception {
        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                .content(paidRide("\"payment\":{\"source\":\"WALLET\"}"))).andExpect(status().isBadRequest());
        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                .content(paidRide("\"payment\":{\"source\":\"CASH\"}").replace("\"providerUserId\":\"drv-1\",", "")))
                .andExpect(status().isBadRequest());
        verify(ledger, never()).post(any());
    }

    @Test
    void aSaleTheWalletRefusesForGoodIsA409SaleRefused() throws Exception {
        when(ledger.post(any())).thenReturn(posting(false, 2));
        when(sales.book(any(), any(), any(), any(), any(), any()))
                .thenThrow(new com.railcab.franchise.domain.commission.SaleRefusedException("INSUFFICIENT_BALANCE", "no money"));

        withSalesJournal(true).perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(paidRide("\"payment\":{\"source\":\"WALLET\",\"payerUserId\":\"rider-1\"}")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("SALE_REFUSED"));
    }
}
