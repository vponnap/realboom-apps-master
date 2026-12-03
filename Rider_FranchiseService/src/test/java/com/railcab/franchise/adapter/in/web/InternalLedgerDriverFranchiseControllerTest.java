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
import com.railcab.franchise.application.PostingFranchiseUseCase;
import com.railcab.franchise.application.SaleJournalUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.SaleJournalProperties;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.commission.CommissionBreakdown;
import com.railcab.franchise.domain.commission.CommissionParty;

/**
 * D9: a ride is shared under the driver's own franchise, not the pickup point's: its plan applies and its owner is the OWNER. A
 * company-run driver keeps the franchise the caller named.
 */
class InternalLedgerDriverFranchiseControllerTest {

    private static final String PATH = "/api/v1/franchise/internal/ledger/postings";
    private static final String BODY = """
            {"tenantId":"org-a","franchiseId":"pickup-f","eventId":"ride:r1","eventType":"RIDE_COMPLETED","vertical":"BESTRIDE_RIDER_APP",
             "gross":{"code":"INR","value":100.00},"occurredOn":"2026-11-03","providerUserId":"driver-1"}""";

    private final CommissionLedgerUseCase ledger = mock(CommissionLedgerUseCase.class);
    private final FranchiseUseCase franchises = mock(FranchiseUseCase.class);
    private final CommissionSettlementUseCase settlement = mock(CommissionSettlementUseCase.class);
    private final PostingFranchiseUseCase postingFranchises = mock(PostingFranchiseUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalLedgerController(ledger, franchises, settlement,
                    mock(SaleJournalUseCase.class), new SaleJournalProperties(false), null, postingFranchises))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    private static FranchiseView franchise(String id, String owner) {
        return FranchiseView.of(id, id, id, owner, "ACTIVE", List.of(new ApplicationView("BESTRIDE_RIDER_APP", 5, 0, BigDecimal.TEN, "INR")));
    }

    private void posted() {
        when(ledger.post(any())).thenReturn(new Posting(new CommissionBreakdown(new BigDecimal("100.00"), new BigDecimal("100.00"),
                BigDecimal.ZERO, List.of()), List.of(), false));
        when(settlement.settle(any(), any(), any(), any())).thenReturn(new CommissionSettlementUseCase.Result(
                CommissionSettlementUseCase.Status.DISABLED, 0, 0));
    }

    @Test
    void theDriversOwnFranchiseAndItsOwnerAreUsedInsteadOfThePickupFranchise() throws Exception {
        when(postingFranchises.franchiseOf("org-a", "BESTRIDE_RIDER_APP", "pickup-f", "driver-1")).thenReturn("driver-f");
        when(franchises.byId("org-a", "driver-f")).thenReturn(Optional.of(franchise("driver-f", "owner-of-driver")));
        posted();

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.wallet").value("DISABLED"));

        ArgumentCaptor<PostCommand> command = ArgumentCaptor.forClass(PostCommand.class);
        verify(ledger).post(command.capture());
        assertThat(command.getValue().franchiseId()).isEqualTo("driver-f");
        assertThat(command.getValue().partyRefs()).containsEntry(CommissionParty.OWNER, "owner-of-driver")
                .containsEntry(CommissionParty.PROVIDER, "driver-1");
        verify(franchises, never()).byId("org-a", "pickup-f");
        verify(settlement).settle("org-a", "driver-f", "ride:r1", "BESTRIDE_RIDER_APP");
    }

    @Test
    void aCompanyRunDriverOfACompanyRunRideStaysCompanyRun() throws Exception {
        when(postingFranchises.franchiseOf("org-a", "BESTRIDE_RIDER_APP", null, "driver-1")).thenReturn(null);
        posted();

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY.replace("\"franchiseId\":\"pickup-f\",", "")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.wallet").value("ORGANIZATION_SALE"));

        ArgumentCaptor<PostCommand> command = ArgumentCaptor.forClass(PostCommand.class);
        verify(ledger).post(command.capture());
        assertThat(command.getValue().franchiseId()).isNull();
        assertThat(command.getValue().partyRefs()).doesNotContainKey(CommissionParty.OWNER);
    }

    @Test
    void anUnknownDriverFranchiseIsANotFound() throws Exception {
        when(postingFranchises.franchiseOf(any(), any(), any(), any())).thenReturn("gone-f");
        when(franchises.byId("org-a", "gone-f")).thenReturn(Optional.empty());

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());
        verify(ledger, never()).post(any());
    }
}
