package com.railcab.wallet.application;

import com.railcab.wallet.common.money.LedgerCurrency;
import java.math.BigDecimal;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.HoldView;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Hold;
import com.railcab.wallet.domain.model.HoldStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.HoldRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Service-token calls: input validation, idempotent replay (no second posting), limits and policy gates. */
class InternalWalletUseCaseTest {

    private static final String TENANT = "org-a";
    private final Instant now = Instant.parse("2026-10-01T08:00:00Z");
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final PostingService posting = mock(PostingService.class);
    private final HoldRepository holds = mock(HoldRepository.class);
    private final AppPolicy policy = mock(AppPolicy.class);
    private InternalWalletUseCase useCase;
    private final CallerIdentity service = new CallerIdentity("svc", null, List.of(), null, TENANT, true);

    @BeforeEach
    void setUp() {
        WalletSettings s = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1000"), Duration.ofMinutes(30),
                Duration.ofHours(1), true, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        useCase = build(s);
        when(posting.findReplay(any())).thenReturn(Optional.empty());
    }

    private InternalWalletUseCase build(WalletSettings s) {
        return new InternalWalletUseCase(posting, holds, ports.links, policy, new IdempotencyService(),
                s, new MutableClock(now), mock(PlatformTransactionManager.class));
    }

    private static JournalView journal(UUID id) {
        return new JournalView(id.toString(), "CONSUME", "POSTED", "APP", "k", "svc", "SERVICE", "u1", null, null, null,
                null, "c", null, LedgerCurrency.amount(new BigDecimal("10.00")), false);
    }

    private Hold hold(UUID id) {
        return new Hold(id, TENANT, UUID.randomUUID(), "u1", "APP", "ORDER", "o1", Money.of("10"), Money.ZERO,
                HoldStatus.OPEN, now.plusSeconds(60), UUID.randomUUID(), null, now);
    }

    // ---- consume ----

    @Test
    void consumeRequiresAKeyAndFieldsAndRespectsTheSingleConsumeLimit() {
        WalletCommands.Consume ok = new WalletCommands.Consume("u1", "APP", new BigDecimal("10"), "ORDER", "o1", "d");
        assertThatThrownBy(() -> useCase.consume(service, null, "c", ok)).satisfies(e ->
                assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
        assertThatThrownBy(() -> useCase.consume(service, "k", "c",
                new WalletCommands.Consume("u1", "APP", new BigDecimal("10"), " ", "o1", "d"))).hasMessageContaining("referenceType");
        assertThatThrownBy(() -> useCase.consume(service, "k", "c",
                new WalletCommands.Consume("u1", "APP", new BigDecimal("1000.01"), "ORDER", "o1", "d")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.LIMIT_EXCEEDED));
        verify(posting, never()).consume(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void consumeReplayReturnsTheOriginalAndNeverPostsTwice() {
        JournalView original = journal(UUID.randomUUID());
        when(posting.findReplay(any())).thenReturn(Optional.of(original));
        assertThat(useCase.consume(service, "k", "c", new WalletCommands.Consume("u1", "APP", new BigDecimal("10"), "ORDER", "o1", "d")))
                .isSameAs(original);
        verify(posting, never()).consume(any(), any(), any(), any(), any(), any(), any());
        verify(policy, never()).requireConsumer(any());
    }

    @Test
    void consumePostsAfterThePolicyAllowsIt() {
        JournalView posted = journal(UUID.randomUUID());
        when(posting.consume(any(), eq("u1"), eq("APP"), eq(Money.of("10")), eq("ORDER"), eq("o1"), eq("d")))
                .thenReturn(posted);
        assertThat(useCase.consume(service, "k", "c", new WalletCommands.Consume("u1", "APP", new BigDecimal("10"), "ORDER", "o1", "d")))
                .isSameAs(posted);
        verify(policy).requireConsumer("APP");

        doThrow(new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "off")).when(policy).requireConsumer("OFF");
        assertThatThrownBy(() -> useCase.consume(service, "k2", "c",
                new WalletCommands.Consume("u1", "OFF", new BigDecimal("10"), "ORDER", "o1", "d"))).isInstanceOf(WalletDomainException.class);
    }

    // ---- ride settlements ----

    private static WalletCommands.RideSettlement settlement(String payer, String payee, String amount, String fee) {
        return new WalletCommands.RideSettlement(payer, payee, "APP", TestAmounts.dec(amount), TestAmounts.dec(fee), "RIDE", "r1", "d");
    }

    @Test
    void rideSettlementRefusesBadInputBeforeAnythingIsPosted() {
        assertThatThrownBy(() -> useCase.settleRide(service, null, "c", settlement("u1", "d1", "100", "10")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
        assertThatThrownBy(() -> useCase.settleRide(service, "k", "c", settlement("u1", "u1", "100", "10")))
                .hasMessageContaining("different");
        assertThatThrownBy(() -> useCase.settleRide(service, "k", "c", settlement("u1", "d1", "100", "100")))
                .hasMessageContaining("platformFee");
        assertThatThrownBy(() -> useCase.settleRide(service, "k", "c", settlement("u1", "d1", "1000.01", "10")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.LIMIT_EXCEEDED));
        verify(posting, never()).settleRide(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rideSettlementReplayNeverPostsTwiceAndAFirstCallChecksThePolicy() {
        JournalView original = journal(UUID.randomUUID());
        when(posting.findReplay(any())).thenReturn(Optional.of(original));
        assertThat(useCase.settleRide(service, "k", "c", settlement("u1", "d1", "100", "10"))).isSameAs(original);
        verify(posting, never()).settleRide(any(), any(), any(), any(), any(), any(), any(), any(), any());

        JournalView posted = journal(UUID.randomUUID());
        when(posting.findReplay(any())).thenReturn(Optional.empty());
        when(posting.settleRide(any(), eq("u1"), eq("d1"), eq("APP"), eq(Money.of("100")), eq(Money.of("10")), eq("RIDE"),
                eq("r1"), eq("d"))).thenReturn(posted);
        assertThat(useCase.settleRide(service, "k", "c", settlement("u1", "d1", "100", "10"))).isSameAs(posted);
        verify(policy).requireConsumer("APP");
    }

    // ---- holds ----

    @Test
    void openHoldUsesDefaultTtlAndBoundsTheRequestedOne() {
        UUID j = UUID.randomUUID();
        UUID holdId = UUID.randomUUID();
        when(posting.openHold(any(), any(), any(), any(), any(), any(), any())).thenReturn(journal(j));
        when(holds.findByJournal(j)).thenReturn(Optional.of(hold(holdId)));

        HoldView view = useCase.openHold(service, "k", "c", new WalletCommands.OpenHold("u1", "APP", new BigDecimal("10"), "ORDER", "o1", null));
        assertThat(view.holdId()).isEqualTo(holdId.toString());
        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(posting).openHold(any(), any(), any(), any(), any(), any(), ttl.capture());
        assertThat(ttl.getValue()).isEqualTo(Duration.ofMinutes(30));

        assertThatThrownBy(() -> useCase.openHold(service, "k", "c",
                new WalletCommands.OpenHold("u1", "APP", new BigDecimal("10"), "ORDER", "o1", 0))).hasMessageContaining("positive");
        assertThatThrownBy(() -> useCase.openHold(service, "k", "c",
                new WalletCommands.OpenHold("u1", "APP", new BigDecimal("10"), "ORDER", "o1", 3601))).hasMessageContaining("at most 3600");
        assertThat(useCase.openHold(service, "k", "c",
                new WalletCommands.OpenHold("u1", "APP", new BigDecimal("10"), "ORDER", "o1", 120))).isNotNull();
    }

    @Test
    void openHoldReplayAndMissingHoldRowBehaveSafely() {
        UUID j = UUID.randomUUID();
        when(posting.findReplay(any())).thenReturn(Optional.of(journal(j)));
        when(holds.findByJournal(j)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.openHold(service, "k", "c",
                new WalletCommands.OpenHold("u1", "APP", new BigDecimal("10"), "ORDER", "o1", null)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("No hold for journal");
        verify(posting, never()).openHold(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void captureAndReleaseHandleReplayMalformedIdsAndPosting() {
        UUID id = UUID.randomUUID();
        UUID j = UUID.randomUUID();
        when(posting.captureHold(any(), eq(id), eq(Money.of("4")))).thenReturn(journal(j));
        when(posting.releaseHold(any(), eq(id))).thenReturn(journal(j));
        when(holds.findByJournal(j)).thenReturn(Optional.of(hold(id)));
        assertThat(useCase.capture(service, "k", "c", id.toString(), new BigDecimal("4")).holdId()).isEqualTo(id.toString());
        assertThat(useCase.release(service, "k", "c", id.toString()).holdId()).isEqualTo(id.toString());
        assertThatThrownBy(() -> useCase.capture(service, "k", "c", "bad", new BigDecimal("4"))).satisfies(e ->
                assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> useCase.release(service, "k", "c", null)).isInstanceOf(WalletDomainException.class);

        when(posting.findReplay(any())).thenReturn(Optional.of(journal(j)));
        assertThat(useCase.capture(service, "k", "c", id.toString(), new BigDecimal("4"))).isNotNull();
        assertThat(useCase.release(service, "k", "c", id.toString())).isNotNull();
    }

    // ---- refund / purchase / grant ----

    @Test
    void refundValidatesAndReplays() {
        UUID original = UUID.randomUUID();
        JournalView refunded = journal(UUID.randomUUID());
        when(posting.refund(any(), eq(original), eq(Money.of("3")), eq("oops"))).thenReturn(refunded);
        assertThat(useCase.refund(service, "k", "c", new WalletCommands.Refund(original.toString(), new BigDecimal("3"), "oops")))
                .isSameAs(refunded);
        assertThatThrownBy(() -> useCase.refund(service, "k", "c", new WalletCommands.Refund("x", new BigDecimal("3"), "oops")))
                .hasMessageContaining("originalJournalId");
        assertThatThrownBy(() -> useCase.refund(service, "k", "c", new WalletCommands.Refund(original.toString(), new BigDecimal("3"), " ")))
                .hasMessageContaining("reason");
        when(posting.findReplay(any())).thenReturn(Optional.of(journal(UUID.randomUUID())));
        assertThat(useCase.refund(service, "k2", "c", new WalletCommands.Refund(original.toString(), new BigDecimal("3"), "oops"))
                .replayed()).isFalse();
        verify(posting).refund(any(), any(), any(), any());
    }

    @Test
    void purchaseIsRefusedWhileDisabledAndOtherwiseNeedsAnIssuerApp() {
        WalletCommands.Purchase cmd = new WalletCommands.Purchase("u1", "APP", new BigDecimal("10"), "pay-1");
        WalletSettings off = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1000"), Duration.ofMinutes(30),
                Duration.ofHours(1), false, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        assertThatThrownBy(() -> build(off).purchase(service, "k", "c", cmd)).satisfies(e ->
                assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.PURCHASE_DISABLED));

        JournalView posted = journal(UUID.randomUUID());
        when(posting.purchase(any(), eq("u1"), eq("APP"), eq(Money.of("10")), eq("pay-1"))).thenReturn(posted);
        assertThat(useCase.purchase(service, "k", "c", cmd)).isSameAs(posted);
        verify(policy).requireIssuer("APP");
        assertThatThrownBy(() -> useCase.purchase(service, "k", "c", new WalletCommands.Purchase("u1", "APP", new BigDecimal("10"), " ")))
                .hasMessageContaining("paymentId");
        when(posting.findReplay(any())).thenReturn(Optional.of(posted));
        assertThat(useCase.purchase(service, "k", "c", cmd)).isSameAs(posted);
        verify(posting).purchase(any(), any(), any(), any(), any());
    }

    @Test
    void grantNeedsReferenceAndAnIssuerAppAndReplaysIdempotently() {
        JournalView posted = journal(UUID.randomUUID());
        WalletCommands.ServiceGrant cmd = new WalletCommands.ServiceGrant("u1", "APP", new BigDecimal("10"), "promo", "PROMO", "p1");
        when(posting.grant(any(), eq("u1"), eq("APP"), eq(Money.of("10")), eq("promo"), eq("PROMO"), eq("p1")))
                .thenReturn(posted);
        assertThat(useCase.grant(service, "k", "c", cmd)).isSameAs(posted);
        verify(policy).requireIssuer("APP");
        assertThatThrownBy(() -> useCase.grant(service, "k", "c",
                new WalletCommands.ServiceGrant("u1", "APP", new BigDecimal("10"), "promo", "PROMO", null)))
                .hasMessageContaining("referenceId");
        when(posting.findReplay(any())).thenReturn(Optional.of(posted));
        assertThat(useCase.grant(service, "k", "c", cmd)).isSameAs(posted);
        verify(posting).grant(any(), any(), any(), any(), any(), any(), any());
    }

    // ---- offline cash ----

    @Test
    void offlineCollectionAndSettlementGoToTheirOwnPostingMethods() {
        JournalView collected = journal(UUID.randomUUID());
        JournalView settled = journal(UUID.randomUUID());
        WalletCommands.OfflineCash cmd = new WalletCommands.OfflineCash("col", "APP", new BigDecimal("10"), "note", "CASH", "r1");
        when(posting.offlineCollection(any(), eq("col"), eq("APP"), eq(Money.of("10")), eq("CASH"), eq("r1"), eq("note")))
                .thenReturn(collected);
        when(posting.offlineSettlement(any(), eq("col"), eq("APP"), eq(Money.of("10")), eq("CASH"), eq("r1"), eq("note")))
                .thenReturn(settled);
        assertThat(useCase.recordOfflineCollection(service, "k", "c", cmd)).isSameAs(collected);
        assertThat(useCase.settleOfflineCollection(service, "k", "c", cmd)).isSameAs(settled);
        verify(policy, org.mockito.Mockito.times(2)).requireEnabled("APP");
        assertThatThrownBy(() -> useCase.recordOfflineCollection(service, "k", "c",
                new WalletCommands.OfflineCash(" ", "APP", new BigDecimal("10"), "n", "CASH", "r1"))).hasMessageContaining("collectorUserId");
        when(posting.findReplay(any())).thenReturn(Optional.of(collected));
        assertThat(useCase.settleOfflineCollection(service, "k", "c", cmd)).isSameAs(collected);
    }

    // ---- links / activation ----

    /** The wallet no longer stores agent links: the call validates, answers the existing link or an unstored placeholder. */
    @Test
    void linkCustomerStoresNothingAndAnswersAPlaceholder() {
        AgentLinkView answer = useCase.linkCustomer(service, new WalletCommands.LinkCustomer("c1", "a1", "APP", "agent_load"));

        assertThat(answer.customerUserId()).isEqualTo("c1");
        assertThat(answer.agentUserId()).isEqualTo("a1");
        assertThat(answer.status()).isEqualTo("ENDED");
        assertThat(ports.linksById).isEmpty();
        verify(policy).requireEnabled("APP");
        assertThatThrownBy(() -> useCase.linkCustomer(service, new WalletCommands.LinkCustomer("x", "x", "APP", "AGENT_LOAD")))
                .hasMessageContaining("themselves");
        assertThatThrownBy(() -> useCase.linkCustomer(service, new WalletCommands.LinkCustomer("c", "a", "APP", "NOPE")))
                .hasMessageContaining("source");
    }

    @Test
    void linkCustomerAnswersAnExistingActiveLinkUnchanged() {
        ports.links.insertIfNoActive(new com.railcab.wallet.domain.model.AgentLink(UUID.randomUUID(), service.tenantId(), "c1",
                "a0", "APP", com.railcab.wallet.domain.model.LinkSource.AGENT_LOAD,
                com.railcab.wallet.domain.model.LinkStatus.ACTIVE, java.time.Instant.parse("2026-01-01T00:00:00Z"), null, null));

        AgentLinkView answer = useCase.linkCustomer(service, new WalletCommands.LinkCustomer("c1", "a1", "APP", "AGENT_LOAD"));

        assertThat(answer.agentUserId()).isEqualTo("a0");
        assertThat(answer.status()).isEqualTo("ACTIVE");
        assertThat(ports.linksById).hasSize(1);
    }

    /** The wallet pays no activation commission: the call validates its input and always answers null, posting nothing. */
    @Test
    void activationValidatesAndPostsNothing() {
        assertThat(useCase.activation(service, "k", "c", new WalletCommands.Activation("c1", "APP", "ref-1"))).isNull();
        verify(policy).requireEnabled("APP");
        assertThatThrownBy(() -> useCase.activation(service, null, "c", new WalletCommands.Activation("c1", "APP", "r")))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> useCase.activation(service, "k", "c", new WalletCommands.Activation("c1", "APP", " ")))
                .hasMessageContaining("referenceId");
    }
}
