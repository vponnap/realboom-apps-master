package com.railcab.wallet.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.PayoutBalanceView;
import com.railcab.wallet.application.view.PayoutView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Agent and franchise payouts (docs/FRANCHISE_PLAN.md step 9): settled balance only, maker-checker, paid, returned, rejected. */
class PayoutUseCaseTest {

    private static final String TENANT = "t1";
    private static final String APP = "BESTRIDE";
    private static final String CALLBACK = "http://wallet.test";
    private static final CallerIdentity SERVICE = new CallerIdentity("SERVICE:franchise", "SERVICE", List.of("SERVICE"), null, TENANT, true);
    private static final CallerIdentity AGENT = new CallerIdentity("agent-1", "AGENT", List.of("AGENT"), null, TENANT, false);
    private static final CallerIdentity OWNER = new CallerIdentity("owner-1", "FRANCHISE_OWNER", List.of("FRANCHISE_OWNER"), null, TENANT,
            false, List.of("fr-1"));
    private static final CallerIdentity ADMIN = new CallerIdentity("admin-1", "ADMIN", List.of("ADMIN"), null, TENANT, false);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final InMemoryPayouts payoutRows = new InMemoryPayouts();
    private final IdempotencyService idempotency = new IdempotencyService();
    private final ApprovalWorkflow workflow = mock(ApprovalWorkflow.class);
    private final ApprovalSigner signer = new ApprovalSigner("payout-test-secret");
    private final ObjectMapper json = new ObjectMapper();
    private PostingService posting;
    private SaleUseCase sales;
    private PayoutUseCase payouts;
    private int keys;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, idempotency, clock, mock(PlatformTransactionManager.class));
        sales = new SaleUseCase(posting, mock(AppPolicy.class), idempotency);
        payouts = payouts(Money.ZERO, CALLBACK);
        when(workflow.submit(any(), anyString())).thenReturn(new ApprovalWorkflow.Submitted("cr-1", "PENDING"));
    }

    private PayoutUseCase payouts(Money threshold, String callback) {
        return new PayoutUseCase(payoutRows, ports.accounts, posting, mock(AppPolicy.class), idempotency, workflow, signer,
                new PayoutSettings(threshold, "wallet-payout-approval"), json, clock, mock(PlatformTransactionManager.class), callback);
    }

    private String key() {
        clock.advance(Duration.ofSeconds(1));
        return "k-" + (++keys);
    }

    /** Books a settled wallet-free sale crediting the agent and the franchise. */
    private void earn(String eventId, String agentAmount, String franchiseAmount) {
        BigDecimal gross = new BigDecimal(agentAmount).add(new BigDecimal(franchiseAmount));
        new SaleUseCase(posting, mock(AppPolicy.class), idempotency, new SettlementSettings(Set.of(), null)).sale(SERVICE, key(), "c",
                new WalletCommands.Sale(APP, "RIDE_COMPLETED", eventId, gross, WalletCommands.SaleSource.GATEWAY, null, List.of(
                        new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.AGENT, "agent-1", new BigDecimal(agentAmount)),
                        new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.FRANCHISE, "fr-1", new BigDecimal(franchiseAmount)))));
    }

    private Money balance(AccountType type, String owner) {
        return ports.accounts.find(AccountKey.party(TENANT, type, owner)).map(Account::balance).orElse(Money.ZERO);
    }

    private PayoutView ask(String amount, String key) {
        return payouts.requestAgent(AGENT, "agent-token", key, APP, new BigDecimal(amount), "monthly");
    }

    @SuppressWarnings("unchecked")
    private String approvalBody(String approvedBy) throws Exception {
        ArgumentCaptor<ApprovalWorkflow.Submission> sent = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow, org.mockito.Mockito.atLeastOnce()).submit(sent.capture(), anyString());
        Map<String, Object> body = new HashMap<>();
        body.put("changeRequestId", "cr-1");
        body.put("approvedBy", approvedBy);
        body.put("after", sent.getValue().after());
        return json.writeValueAsString(body);
    }

    @Test
    void aPayoutReservesTheSettledEarningsAndGoesForApproval() {
        earn("e-1", "100.00", "300.00");

        PayoutView payout = ask("60.00", key());

        assertThat(payout.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(payout.changeRequestId()).isEqualTo("cr-1");
        assertThat(payout.accountType()).isEqualTo("AGENT_EARNINGS");
        ArgumentCaptor<ApprovalWorkflow.Submission> sent = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow).submit(sent.capture(), org.mockito.ArgumentMatchers.eq("agent-token"));
        assertThat(sent.getValue().subjectType()).isEqualTo(PayoutConstants.PAYOUT_SUBJECT_TYPE);
        assertThat(sent.getValue().callbackUrl()).isEqualTo(CALLBACK + PayoutConstants.PAYOUT_APPLY_PATH);
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).as("nothing moves before approval").isEqualTo(Money.of("100"));
        PayoutBalanceView view = payouts.myBalance(AGENT);
        assertThat(view.reserved().value()).isEqualByComparingTo("60.00");
        assertThat(view.available().value()).isEqualByComparingTo("40.00");
        assertRefused(() -> ask("40.01", key()), WalletErrorCode.INSUFFICIENT_BALANCE);
    }

    @Test
    void pendingEarningsCanNotBePaidOut() {
        sales.sale(SERVICE, key(), "c", new WalletCommands.Sale(APP, "RIDE_COMPLETED", "p-1", new BigDecimal("50.00"),
                WalletCommands.SaleSource.GATEWAY, null, List.of(
                        new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.AGENT, "agent-1", new BigDecimal("50.00")))));

        assertThat(payouts.myBalance(AGENT).pending().value()).isEqualByComparingTo("50.00");
        assertRefused(() -> ask("10.00", key()), WalletErrorCode.INSUFFICIENT_BALANCE);
        verify(workflow, never()).submit(any(), anyString());
    }

    @Test
    void aServiceReadsAnOwnersSettledAndPendingEarningsOfItsOwnOrganizationOnly() {
        earn("e-s", "100.00", "300.00");
        sales.sale(SERVICE, key(), "c", new WalletCommands.Sale(APP, "RIDE_COMPLETED", "p-s", new BigDecimal("50.00"),
                WalletCommands.SaleSource.GATEWAY, null, List.of(
                        new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.FRANCHISE, "fr-1", new BigDecimal("50.00")))));
        ask("60.00", key());

        PayoutBalanceView agent = payouts.earningsBalance(TENANT, "agent", "agent-1");
        PayoutBalanceView franchise = payouts.earningsBalance(TENANT, "FRANCHISE", "fr-1");

        assertThat(agent.settled().value()).isEqualByComparingTo("100.00");
        assertThat(agent.reserved().value()).isEqualByComparingTo("60.00");
        assertThat(agent.available().value()).isEqualByComparingTo("40.00");
        assertThat(franchise.settled().value()).isEqualByComparingTo("300.00");
        assertThat(franchise.pending().value()).isEqualByComparingTo("50.00");
        assertThat(franchise.available().value()).isEqualByComparingTo("300.00");
        assertThat(payouts.ownerPayouts(TENANT, "AGENT", "agent-1", WalletQueryService.Paging.of(0, 20)).totalElements()).isEqualTo(1);
        assertThat(payouts.earningsBalance("t2", "AGENT", "agent-1").settled().value()).as("another organization sees nothing")
                .isEqualByComparingTo("0");
        assertThat(payouts.ownerPayouts("t2", "AGENT", "agent-1", WalletQueryService.Paging.of(0, 20)).totalElements()).isZero();
        assertRefused(() -> payouts.earningsBalance(TENANT, "CUSTOMER", "agent-1"), WalletErrorCode.VALIDATION_ERROR);
    }

    @Test
    void aDoubleSubmitIsTheSamePayout() {
        earn("e-2", "100.00", "1.00");
        String key = key();

        PayoutView first = ask("30.00", key);
        PayoutView again = ask("30.00", key);

        assertThat(again.payoutId()).isEqualTo(first.payoutId());
        assertThat(again.replayed()).isTrue();
        verify(workflow, times(1)).submit(any(), anyString());
        assertThat(payouts.myBalance(AGENT).reserved().value()).isEqualByComparingTo("30.00");
        assertRefused(() -> ask("31.00", key), WalletErrorCode.IDEMPOTENCY_CONFLICT);
    }

    @Test
    void anApprovedPayoutIsPostedOnceToPayoutClearing() throws Exception {
        earn("e-3", "100.00", "1.00");
        PayoutView asked = ask("70.00", key());
        String body = approvalBody("checker-1");

        PayoutView approved = payouts.applyApproval(body);
        payouts.applyApproval(body);

        assertThat(approved.status()).isEqualTo("APPROVED");
        assertThat(approved.approvedBy()).isEqualTo("checker-1");
        assertThat(approved.payoutJournalId()).isNotNull();
        assertThat(ports.journals.findById(UUID.fromString(approved.payoutJournalId())).orElseThrow().type())
                .isEqualTo(JournalType.EARNINGS_PAYOUT);
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).as("posted once").isEqualTo(Money.of("30"));
        assertThat(ports.accounts.find(AccountKey.system(TENANT, AccountType.SYS_PAYOUT_CLEARING, APP)).orElseThrow().balance())
                .isEqualTo(Money.of("70"));
        assertThat(payouts.myBalance(AGENT).reserved().value()).isEqualByComparingTo("0.00");
        assertThat(asked.payoutId()).isEqualTo(approved.payoutId());
    }

    @Test
    void theMakerCanNotApproveAndATamperedApprovalIsRefused() throws Exception {
        earn("e-4", "100.00", "1.00");
        ask("50.00", key());

        assertRefused(() -> payouts.applyApproval(unchecked(() -> approvalBody("agent-1"))), WalletErrorCode.FOUR_EYES_REQUIRED);
        String tampered = approvalBody("checker-1").replace("\"amount\":\"50.00\"", "\"amount\":\"99.00\"");
        assertRefused(() -> payouts.applyApproval(tampered), WalletErrorCode.FORBIDDEN);
        assertRefused(() -> payouts.applyApproval("not json"), WalletErrorCode.VALIDATION_ERROR);
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).isEqualTo(Money.of("100"));
    }

    @Test
    void staffRecordPaidAndReturnedPayouts() throws Exception {
        earn("e-5", "100.00", "1.00");
        PayoutView asked = ask("40.00", key());
        assertRefused(() -> payouts.markPaid(ADMIN, asked.payoutId(), "UTR-1"), WalletErrorCode.PAYOUT_STATE);
        payouts.applyApproval(approvalBody("checker-1"));

        PayoutView paid = payouts.markPaid(ADMIN, asked.payoutId(), "UTR-1");
        assertThat(paid.status()).isEqualTo("PAID");
        assertThat(paid.bankReference()).isEqualTo("UTR-1");
        assertThat(payouts.markPaid(ADMIN, asked.payoutId(), "UTR-1").replayed()).isTrue();

        PayoutView returned = payouts.markReturned(ADMIN, key(), asked.payoutId(), "account closed");
        assertThat(returned.status()).isEqualTo("RETURNED");
        assertThat(returned.statusReason()).isEqualTo("account closed");
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).as("the money is back").isEqualTo(Money.of("100"));
        assertThat(payouts.markReturned(ADMIN, key(), asked.payoutId(), "again").replayed()).isTrue();
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).as("returned once").isEqualTo(Money.of("100"));
        assertRefused(() -> payouts.reject(ADMIN, asked.payoutId(), "late"), WalletErrorCode.PAYOUT_STATE);
    }

    @Test
    void aRejectedPayoutFreesItsReservation() {
        earn("e-6", "100.00", "1.00");
        PayoutView asked = ask("90.00", key());

        PayoutView rejected = payouts.reject(ADMIN, asked.payoutId(), "refused in change requests");

        assertThat(rejected.status()).isEqualTo("REJECTED");
        assertThat(payouts.reject(ADMIN, asked.payoutId(), "again").replayed()).isTrue();
        assertThat(payouts.myBalance(AGENT).available().value()).isEqualByComparingTo("100.00");
        assertRefused(() -> payouts.markReturned(ADMIN, key(), asked.payoutId(), "x"), WalletErrorCode.PAYOUT_STATE);
    }

    @Test
    void belowTheThresholdAPayoutIsApprovedAtOnce() {
        earn("e-7", "100.00", "1.00");
        PayoutUseCase direct = payouts(Money.of("1000"), "");

        PayoutView payout = direct.requestAgent(AGENT, null, key(), APP, new BigDecimal("25.00"), null);

        assertThat(payout.status()).isEqualTo("APPROVED");
        assertThat(payout.approvedBy()).isEqualTo(PayoutConstants.AUTO_APPROVER);
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).isEqualTo(Money.of("75"));
        verify(workflow, never()).submit(any(), anyString());
        assertRefused(() -> direct.requestAgent(AGENT, "t", key(), APP, new BigDecimal("1000.00"), null),
                WalletErrorCode.DOWNSTREAM_UNAVAILABLE);
    }

    @Test
    void aFranchisePayoutNeedsTheFranchiseInTheCallersToken() {
        earn("e-8", "1.00", "300.00");

        assertRefused(() -> payouts.requestFranchise(AGENT, "t", key(), "fr-1", APP, new BigDecimal("10.00"), null),
                WalletErrorCode.FORBIDDEN);
        assertRefused(() -> payouts.franchiseBalance(AGENT, "fr-1"), WalletErrorCode.FORBIDDEN);
        PayoutView payout = payouts.requestFranchise(OWNER, "owner-token", key(), "fr-1", APP, new BigDecimal("200.00"), null);

        assertThat(payout.ownerType()).isEqualTo("FRANCHISE");
        assertThat(payout.accountType()).isEqualTo("FRANCHISE_EARNINGS");
        assertThat(payouts.franchiseBalance(OWNER, "fr-1").available().value()).isEqualByComparingTo("100.00");
        assertThat(payouts.franchisePayouts(OWNER, "fr-1", WalletQueryService.Paging.of(0, 20)).content()).hasSize(1);
        assertThat(payouts.myPayouts(AGENT, WalletQueryService.Paging.of(0, 20)).content()).isEmpty();
    }

    @Test
    void aFailedSubmissionLeavesNothingBehind() {
        earn("e-9", "100.00", "1.00");
        when(workflow.submit(any(), anyString())).thenThrow(new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "down"));
        String key = key();

        assertRefused(() -> ask("50.00", key), WalletErrorCode.DOWNSTREAM_UNAVAILABLE);
        assertThat(payoutRows.rows).isEmpty();

        org.mockito.Mockito.doReturn(new ApprovalWorkflow.Submitted("cr-2", "PENDING")).when(workflow).submit(any(), anyString());
        assertThat(ask("50.00", key).changeRequestId()).as("the same key can be retried").isEqualTo("cr-2");
    }

    @Test
    void anotherOrganizationNeverSeesOrChangesThePayout() {
        earn("e-10", "100.00", "1.00");
        PayoutView asked = ask("10.00", key());
        CallerIdentity otherAdmin = new CallerIdentity("admin-2", "ADMIN", List.of("ADMIN"), null, "t2", false);

        assertRefused(() -> payouts.adminGet(otherAdmin, asked.payoutId()), WalletErrorCode.NOT_FOUND);
        assertRefused(() -> payouts.reject(otherAdmin, asked.payoutId(), "x"), WalletErrorCode.NOT_FOUND);
        assertThat(payouts.adminList(otherAdmin, null, null, null, WalletQueryService.Paging.of(0, 20)).content()).isEmpty();
        assertThat(payouts.adminList(ADMIN, "AGENT", "agent-1", "PENDING_APPROVAL", WalletQueryService.Paging.of(0, 20)).content())
                .hasSize(1);
        assertThat(payouts.adminGet(ADMIN, asked.payoutId()).payoutId()).isEqualTo(asked.payoutId());
    }

    @Test
    void badRequestsAreRefused() {
        assertRefused(() -> ask("10.00", null), WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        assertRefused(() -> ask("0", key()), WalletErrorCode.VALIDATION_ERROR);
        assertRefused(() -> payouts.requestAgent(AGENT, "t", key(), APP, BigDecimal.ONE, "x".repeat(501)), WalletErrorCode.VALIDATION_ERROR);
        assertRefused(() -> payouts.requestAgent(AGENT, null, key(), APP, BigDecimal.ONE, null), WalletErrorCode.FORBIDDEN);
        assertRefused(() -> payouts.adminGet(ADMIN, "not-a-uuid"), WalletErrorCode.NOT_FOUND);
        assertRefused(() -> payouts.adminList(ADMIN, "NOBODY", null, null, WalletQueryService.Paging.of(0, 20)),
                WalletErrorCode.VALIDATION_ERROR);
    }

    private interface Body {
        String get() throws Exception;
    }

    private static String unchecked(Body body) {
        try {
            return body.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertRefused(Runnable call, WalletErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(WalletDomainException.class)
                .extracting(e -> ((WalletDomainException) e).errorCode()).isEqualTo(code);
    }
}
