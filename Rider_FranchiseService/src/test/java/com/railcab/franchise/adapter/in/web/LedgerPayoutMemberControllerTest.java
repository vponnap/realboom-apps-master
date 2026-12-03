package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.EarningsQueryUseCase;
import com.railcab.franchise.application.LedgerQueryUseCase;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.franchise.application.MemberQueryUseCase;
import com.railcab.franchise.application.PayoutUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.MemberRow;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutRequestStore;
import com.railcab.franchise.domain.payout.PayoutStatus;

import jakarta.validation.Validation;

/** The ledger, payout and member endpoints: the person is always the token subject, never a parameter or body field. */
class LedgerPayoutMemberControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "user-7";
    private static final String BASE = "/api/v1/franchise";

    private final LedgerQueryUseCase ledger = mock(LedgerQueryUseCase.class);
    private final PayoutUseCase payouts = mock(PayoutUseCase.class);
    private final MemberQueryUseCase members = mock(MemberQueryUseCase.class);
    private final EarningsQueryUseCase earnings = mock(EarningsQueryUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new LedgerController(ledger, earnings), new PayoutController(payouts, earnings, mapper), new MemberController(members))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static LedgerEntry entry() {
        return new LedgerEntry("e1", TENANT, "f1", "evt-1", "DRIVER_DAILY_SUBSCRIPTION", CommissionParty.OWNER, USER, new BigDecimal("338.98"), "INR", "plan-1", 2,
                Instant.parse("2026-10-31T10:00:00Z"), null);
    }

    private static PayoutRequest payout(PayoutStatus status) {
        return new PayoutRequest("pay-1", TENANT, "f1", CommissionParty.OWNER, USER, new BigDecimal("200.00"), "INR", new BigDecimal("4.00"), new BigDecimal("0.72"),
                new BigDecimal("4.72"), new BigDecimal("195.28"), status, USER, null, null, null, "rule-1", 1, null, null, Instant.parse("2026-10-31T10:00:00Z"), 0);
    }

    @Test
    void ledgerEntriesPassTheFiltersAndThePageAndAnswerTheEntriesNewestFirst() throws Exception {
        when(ledger.entries(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(entry()), 2, 10, 21));

        mvc.perform(get(BASE + "/ledger/entries").param("franchiseId", "f1").param("party", "owner").param("partyRef", "u9").param("eventType", "X")
                .param("from", "2026-10-01").param("to", "2026-10-31").param("page", "2").param("size", "10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].amount.value").value(338.98)).andExpect(jsonPath("$.responseObject.items[0].planVersion").value(2))
                .andExpect(jsonPath("$.responseObject.totalElements").value(21));

        ArgumentCaptor<LedgerQueryUseCase.Query> query = ArgumentCaptor.forClass(LedgerQueryUseCase.Query.class);
        verify(ledger).entries(eq(TENANT), query.capture(), eq(new Paging.Query(2, 10)));
        assertThat(query.getValue()).isEqualTo(new LedgerQueryUseCase.Query("f1", CommissionParty.OWNER, "u9", "X", LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31")));
    }

    @Test
    void theMineEndpointsReadTheWalletForTheTokenSubjectWhateverTheCallerSends() throws Exception {
        WalletEarnings.Entry walletEntry = new WalletEarnings.Entry("le-1", "j-1", "SALE", "CREDIT", new BigDecimal("40.00"), "INR", "RIDE",
                "2026-10-31T10:00:00Z", "Ride", "SALE", "evt-1", "POSTED");
        when(earnings.myEntries(eq(TENANT), eq(USER), any(), any(), any(), any(), any())).thenReturn(new Paging.Result<>(List.of(walletEntry), 0, 20, 1));
        when(earnings.myAccounts(TENANT, USER)).thenReturn(List.of(new EarningsQueryUseCase.Account(EarningsOwnerType.FRANCHISE, "f1", "RBM-00001",
                new WalletEarnings.Balance(EarningsOwnerType.FRANCHISE, "f1", "INR", new BigDecimal("300.00"), new BigDecimal("50.00"),
                        new BigDecimal("60.00"), new BigDecimal("240.00")))));

        mvc.perform(get(BASE + "/ledger/mine/entries").param("partyRef", "somebody-else").param("account", "franchise").param("franchiseId", "f1")
                .param("state", "pending").param("from", "2026-10-01").param("to", "2026-10-31")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].amount.value").value(40.0))
                .andExpect(jsonPath("$.responseObject.items[0].journalType").value("SALE"));
        mvc.perform(get(BASE + "/ledger/mine/statement").param("partyRef", "somebody-else")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.accounts[0].ownerType").value("FRANCHISE"))
                .andExpect(jsonPath("$.responseObject.accounts[0].franchiseCode").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.accounts[0].pending.value").value(50.0))
                .andExpect(jsonPath("$.responseObject.accounts[0].available.value").value(240.0))
                .andExpect(jsonPath("$.responseObject.accounts[0].available.code").value("INR"));
        mvc.perform(get(BASE + "/ledger/mine/entries").param("state", "spent")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/ledger/mine/entries").param("account", "customer")).andExpect(status().isBadRequest());

        verify(earnings).myEntries(TENANT, USER, new EarningsQueryUseCase.AccountRef(EarningsOwnerType.FRANCHISE, "f1"), EarningsState.PENDING,
                LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"), new Paging.Query(0, 20));
        verify(ledger, org.mockito.Mockito.never()).entries(any(), any(), any());
        verify(ledger, org.mockito.Mockito.never()).statement(any(), any());
    }

    @Test
    void theWalletBeingDownIsA503OnTheMineEndpoints() throws Exception {
        when(earnings.myAccounts(TENANT, USER)).thenThrow(new com.railcab.resilient.DownstreamUnavailableException("wallet-service",
                com.railcab.resilient.DownstreamUnavailableException.Reason.CIRCUIT_OPEN, new RuntimeException("open")));

        mvc.perform(get(BASE + "/ledger/mine/statement")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void theStatementIsReadForAFranchiseAndAPeriod() throws Exception {
        var statement = new LedgerQueryUseCase.Statement("f1", LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"),
                List.of(new LedgerQueryUseCase.StatementLine("INR", CommissionParty.OWNER, new BigDecimal("677.96"), 2)),
                List.of(new LedgerQueryUseCase.StatementSummary("INR", new BigDecimal("1694.92"), new BigDecimal("305.08"), new BigDecimal("2000.00"))));
        when(ledger.statement(eq(TENANT), any())).thenReturn(statement);

        mvc.perform(get(BASE + "/ledger/statement").param("franchiseId", "f1").param("from", "2026-10-01").param("to", "2026-10-31")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.summaries[0].gst.value").value(305.08)).andExpect(jsonPath("$.responseObject.summaries[0].gross.value").value(2000.0))
                .andExpect(jsonPath("$.responseObject.lines[0].entries").value(2));
        mvc.perform(get(BASE + "/ledger/statement").param("party", "wizard")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/ledger/entries").param("from", "yesterday")).andExpect(status().isBadRequest());
    }

    @Test
    void aPayoutIsRequestedForTheTokenSubjectAndAnswers201() throws Exception {
        when(payouts.request(eq(TENANT), eq(USER), any(), any(), any())).thenReturn(walletPayout());

        mvc.perform(post(BASE + "/payouts").contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer user-token").header("Idempotency-Key", "k-1")
                .content("{\"requestObject\":{\"franchiseId\":\"f1\",\"party\":\"owner\",\"amount\":{\"code\":\"INR\",\"value\":200},\"appCode\":\"RIDE\",\"note\":\"monthly\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.status").value("PENDING_APPROVAL")).andExpect(jsonPath("$.responseObject.amount.value").value(200.0))
                .andExpect(jsonPath("$.responseObject.payoutId").value("wp-1"));

        ArgumentCaptor<PayoutUseCase.RequestCommand> command = ArgumentCaptor.forClass(PayoutUseCase.RequestCommand.class);
        verify(payouts).request(eq(TENANT), eq(USER), eq("Bearer user-token"), eq("k-1"), command.capture());
        assertThat(command.getValue()).isEqualTo(new PayoutUseCase.RequestCommand("f1", CommissionParty.OWNER, new BigDecimal("200.00"), "INR", "RIDE", "monthly"));
    }

    @Test
    void aPayoutBodyIsValidatedAndAPersonIdInItIsRefused() throws Exception {
        mvc.perform(post(BASE + "/payouts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"franchiseId\":\"\",\"party\":\"owner\",\"amount\":-5,\"currency\":\"rupees\"}}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject[?(@.field=='franchiseId')]").exists()).andExpect(jsonPath("$.responseObject[?(@.field=='amount')]").exists());
        mvc.perform(post(BASE + "/payouts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"franchiseId\":\"f1\",\"party\":\"owner\",\"amount\":5,\"currency\":\"INR\",\"partyUserId\":\"someone\"}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/payouts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"franchiseId\":\"f1\",\"party\":\"wizard\",\"amount\":5,\"currency\":\"INR\"}}")).andExpect(status().isBadRequest());
    }

    @Test
    void thePayoutListsFilterAndTheMineListForcesTheTokenSubject() throws Exception {
        when(payouts.list(eq(TENANT), any(), any())).thenReturn(new Paging.Result<>(List.of(payout(PayoutStatus.APPROVED)), 0, 20, 1));

        mvc.perform(get(BASE + "/payouts").param("status", "approved").param("franchiseId", "f1").param("partyUserId", "u9")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].id").value("pay-1"));
        mvc.perform(get(BASE + "/payouts").param("status", "paid")).andExpect(status().isBadRequest());

        ArgumentCaptor<PayoutRequestStore.Filter> filter = ArgumentCaptor.forClass(PayoutRequestStore.Filter.class);
        verify(payouts).list(eq(TENANT), filter.capture(), any());
        assertThat(filter.getValue()).isEqualTo(new PayoutRequestStore.Filter(PayoutStatus.APPROVED, "f1", "u9"));
    }

    @Test
    void myPayoutsAreReadFromTheWalletForTheTokenSubject() throws Exception {
        when(earnings.myPayouts(eq(TENANT), eq(USER), any(), any())).thenReturn(new Paging.Result<>(List.of(walletPayout()), 0, 20, 1));

        mvc.perform(get(BASE + "/payouts/mine").param("partyUserId", "u9")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].payoutId").value("wp-1"));
        mvc.perform(get(BASE + "/payouts/mine").param("account", "FRANCHISE").param("franchiseId", "f1").param("size", "5")).andExpect(status().isOk());

        verify(earnings).myPayouts(TENANT, USER, new EarningsQueryUseCase.AccountRef(EarningsOwnerType.AGENT, null), new Paging.Query(0, 20));
        verify(earnings).myPayouts(TENANT, USER, new EarningsQueryUseCase.AccountRef(EarningsOwnerType.FRANCHISE, "f1"), new Paging.Query(0, 5));
    }

    private static WalletEarnings.Payout walletPayout() {
        return new WalletEarnings.Payout("wp-1", EarningsOwnerType.FRANCHISE, "f1", "RIDE", new BigDecimal("200.00"), "INR", "PENDING_APPROVAL", "monthly",
                null, null, "2026-10-31T10:00:00Z", false);
    }

    @Test
    void aDecisionUsesTheTokenSubjectAsTheDeciderAndMapsRefusals() throws Exception {
        when(payouts.decide(eq(TENANT), eq(USER), eq("pay-1"), eq(PayoutUseCase.Decision.APPROVE), eq("fine"))).thenReturn(payout(PayoutStatus.APPROVED));
        when(payouts.decide(eq(TENANT), eq(USER), eq("pay-2"), any(), any())).thenThrow(FranchiseException.forbidden("You cannot decide your own payout request"));
        when(payouts.decide(eq(TENANT), eq(USER), eq("pay-3"), any(), any())).thenThrow(FranchiseException.conflict("The payout request was already rejected"));

        mvc.perform(put(BASE + "/payouts/pay-1/decision").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"decision\":\"approve\",\"note\":\"fine\"}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.status").value("APPROVED"));
        mvc.perform(put(BASE + "/payouts/pay-2/decision").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"decision\":\"APPROVE\"}}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        mvc.perform(put(BASE + "/payouts/pay-3/decision").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"decision\":\"APPROVE\"}}"))
                .andExpect(status().isConflict());
        mvc.perform(put(BASE + "/payouts/pay-1/decision").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"decision\":\"maybe\"}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theMemberListIsForTheOwnerFromTheTokenWithPlaceCounts() throws Exception {
        var app = new ApplicationView("MATRIMONY", 20, 2, new BigDecimal("1000"), "INR");
        var row = new MemberRow("m1", "u1", "Asha", "asha@example.com", null, "MATRIMONY", "AGENT", "ACTIVE", null, Instant.parse("2026-10-31T10:00:00Z"));
        when(members.members(eq(TENANT), eq(USER), eq("f1"), eq("MATRIMONY"), any())).thenReturn(
                new MemberQueryUseCase.MemberList("f1", 20, 2, List.of(app), new Paging.Result<>(List.of(row), 0, 20, 1)));
        when(members.members(eq(TENANT), eq(USER), eq("f9"), any(), any())).thenThrow(FranchiseException.notFound("Franchise not found: f9"));

        mvc.perform(get(BASE + "/f1/members").param("applicationCode", "MATRIMONY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.applications[0].agentCount").value(2)).andExpect(jsonPath("$.responseObject.applications[0].agentLimit").value(20))
                .andExpect(jsonPath("$.responseObject.totalAgentCount").value(2)).andExpect(jsonPath("$.responseObject.members.items[0].fullName").value("Asha"));
        mvc.perform(get(BASE + "/f9/members")).andExpect(status().isNotFound());
    }

    @Test
    void anAdministratorListsTheMembersOfAnyFranchiseThroughTheAdminPath() throws Exception {
        var app = new ApplicationView("MATRIMONY", 20, 1, new BigDecimal("1000"), "INR");
        var row = new MemberRow("m1", "u1", "Asha", "asha@example.com", null, "MATRIMONY", "AGENT", "ACTIVE", null, Instant.parse("2026-10-31T10:00:00Z"));
        when(members.membersAsAdmin(eq(TENANT), eq("f1"), eq("MATRIMONY"), any())).thenReturn(
                new MemberQueryUseCase.MemberList("f1", 20, 1, List.of(app), new Paging.Result<>(List.of(row), 0, 20, 1)));
        when(members.membersAsAdmin(eq(TENANT), eq("f9"), any(), any())).thenThrow(FranchiseException.notFound("Franchise not found: f9"));

        mvc.perform(get(BASE + "/admin/f1/members").param("applicationCode", "MATRIMONY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.members.items[0].fullName").value("Asha"));
        mvc.perform(get(BASE + "/admin/f9/members")).andExpect(status().isNotFound());
        org.mockito.Mockito.verify(members, org.mockito.Mockito.never()).members(any(), any(), any(), any(), any());
    }
}
