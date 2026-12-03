package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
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
import com.railcab.franchise.application.PostingPartiesUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.SaleJournalProperties;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.commission.CommissionBreakdown;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.eventtype.UnknownEventTypeException;

/** The posting path's event type check and attribution look-up (steps 5 and 6): what the controller hands over and what it answers. */
class InternalLedgerAttributionControllerTest {

    private static final String PATH = "/api/v1/franchise/internal/ledger/postings";
    private static final String RIDE = """
            {"tenantId":"org-a","franchiseId":"f1","eventId":"ride-completed:r1","eventType":"RIDE_COMPLETED","vertical":"BESTRIDE_RIDER_APP",
             "gross":{"code":"INR","value":118.00},"occurredOn":"2026-11-03","providerUserId":"drv-1","customerUserId":"cust-1"}""";

    private final CommissionLedgerUseCase ledger = mock(CommissionLedgerUseCase.class);
    private final FranchiseUseCase franchises = mock(FranchiseUseCase.class);
    private final CommissionSettlementUseCase settlement = mock(CommissionSettlementUseCase.class);
    private final PostingPartiesUseCase parties = mock(PostingPartiesUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalLedgerController(ledger, franchises, settlement, null,
            new SaleJournalProperties(false), parties)).setControllerAdvice(new GlobalExceptionHandler()).build();

    private void franchiseAndLedger() {
        when(franchises.byId("org-a", "f1")).thenReturn(Optional.of(FranchiseView.of("f1", "RBM-00001", "RBM-00001", "owner-1", "ACTIVE",
                List.of(new ApplicationView("BESTRIDE_RIDER_APP", 5, 0, BigDecimal.TEN, "INR")))));
        when(ledger.post(any())).thenReturn(new Posting(new CommissionBreakdown(new BigDecimal("118"), new BigDecimal("100"),
                new BigDecimal("18"), List.of()), List.of(), false));
        when(settlement.settle(any(), any(), any(), any())).thenReturn(new CommissionSettlementUseCase.Result(
                CommissionSettlementUseCase.Status.DISABLED, 0, 0));
    }

    @Test
    void theCustomerIsHandedOverAndTheAttributedAgentReachesTheLedger() throws Exception {
        franchiseAndLedger();
        doAnswer(call -> {
            Map<CommissionParty, String> refs = call.getArgument(1);
            refs.putIfAbsent(CommissionParty.AGENT, "agent-attributed");
            return null;
        }).when(parties).complete(any(), any());

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(RIDE)).andExpect(status().isOk());

        ArgumentCaptor<PostingPartiesUseCase.Sale> sale = ArgumentCaptor.forClass(PostingPartiesUseCase.Sale.class);
        verify(parties).complete(sale.capture(), any());
        assertThat(sale.getValue()).isEqualTo(new PostingPartiesUseCase.Sale("org-a", "BESTRIDE_RIDER_APP", "RIDE_COMPLETED", "f1", "cust-1"));
        ArgumentCaptor<PostCommand> command = ArgumentCaptor.forClass(PostCommand.class);
        verify(ledger).post(command.capture());
        assertThat(command.getValue().partyRefs()).containsEntry(CommissionParty.AGENT, "agent-attributed")
                .containsEntry(CommissionParty.OWNER, "owner-1").containsEntry(CommissionParty.PROVIDER, "drv-1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theAgentTheCallerNamedIsAlreadyInTheRefsHandedOver() throws Exception {
        franchiseAndLedger();
        ArgumentCaptor<Map<CommissionParty, String>> refs = ArgumentCaptor.forClass(Map.class);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(RIDE.replace("\"customerUserId\"", "\"agentUserId\":\"agent-x\",\"customerUserId\"")))
                .andExpect(status().isOk());

        verify(parties).complete(any(), refs.capture());
        assertThat(refs.getValue()).containsEntry(CommissionParty.AGENT, "agent-x");
    }

    @Test
    void anEventTypeTheCatalogDoesNotKnowIsA400UnknownEventTypeAndNothingIsBooked() throws Exception {
        franchiseAndLedger();
        doThrow(new UnknownEventTypeException("RIDE_TELEPORTED", "Unknown event type RIDE_TELEPORTED")).when(parties).complete(any(), any());

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(RIDE.replace("RIDE_COMPLETED", "RIDE_TELEPORTED")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("UNKNOWN_EVENT_TYPE"));
        verify(ledger, never()).post(any());
    }
}
