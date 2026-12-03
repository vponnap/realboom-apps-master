package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.WalletReplayRequest;
import com.matrimonial.api.dto.WalletReplayResponse;
import com.matrimonial.api.dto.WalletReplayResponse.Status;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.exception.WalletRequestRejectedException;
import com.matrimonial.api.exception.WalletUnavailableException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.service.ops.AuditLogService;
import com.matrimonial.api.service.referral.ReferralRewardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The replay re-sends only what is named, with the original keys; dry run sends nothing; a repeat is a no-op. */
@ExtendWith(MockitoExtension.class)
class WalletReplayServiceTest {

    @Mock
    private PaymentTransactionRepository payments;
    @Mock
    private ReferralRepository referrals;
    @Mock
    private UserRepository users;
    @Mock
    private OfflineCashLedgerService cashLedger;
    @Mock
    private ReferralRewardService rewards;
    @Mock
    private OperationalSettingsService settings;
    @Mock
    private OrganizationVisibility visibility;
    @Mock
    private AuditLogService audit;

    private WalletReplayService service;

    @BeforeEach
    void setUp() {
        WalletProperties properties = new WalletProperties();
        service = new WalletReplayService(payments, referrals, users, cashLedger, rewards, settings, visibility, audit,
                properties);
    }

    private static PaymentTransaction agentFee(String reference, DomainEnums.PaymentStatus status) {
        return PaymentTransaction.builder().id("t1").profileId("p1")
                .type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE).referenceId("p1")
                .amount(new BigDecimal("500.00")).currency("INR").status(status)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE).gatewayReference(reference)
                .createdAt(Instant.parse("2026-09-01T00:00:00Z")).build();
    }

    private void visibleCollection(PaymentTransaction... rows) {
        when(visibility.callerCanSeeProfileId("p1")).thenReturn(true);
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(rows));
    }

    private static WalletReplayRequest collections(boolean dryRun, String... ids) {
        return new WalletReplayRequest(dryRun, new ArrayList<>(List.of(ids)), null);
    }

    @Test
    void dryRunIsTheDefaultAndNeverCallsTheWallet() {
        visibleCollection(agentFee("CASH - r1 - collected by agent agent-9", DomainEnums.PaymentStatus.PENDING));

        WalletReplayResponse response = service.replay("ops", new WalletReplayRequest(null, List.of("p1"), null));

        assertThat(response.dryRun()).isTrue();
        assertThat(response.items()).singleElement().satisfies(item -> {
            assertThat(item.status()).isEqualTo(Status.WOULD_POST);
            assertThat(item.idempotencyKey()).isEqualTo("MATRIMONY:OFFLINE_COLLECTION:p1");
            assertThat(item.call()).contains("collector=agent-9").contains("amount=500.00")
                    .contains("PASUPU_KUMKUMA_MATRIMONY_APP");
        });
        verify(cashLedger, never()).post(any(), any(), any(), any());
        verifyNoInteractions(audit);
    }

    @Test
    void collectionIsPostedWithTheOriginalNoteAmountAndAuditedOnce() {
        visibleCollection(agentFee("UPI - ref 1 - collected by agent agent-9", DomainEnums.PaymentStatus.PENDING));
        when(cashLedger.post("agent-9", "p1", Money.of(new BigDecimal("500.00"), "INR"), "UPI collected by agent-9"))
                .thenReturn(new WalletJournal("j1", "OFFLINE_COLLECTION", Money.of(new BigDecimal("500.00"), "INR"), false));

        WalletReplayResponse response = service.replay("ops", collections(false, "p1"));

        assertThat(response.items().get(0).status()).isEqualTo(Status.POSTED);
        assertThat(response.items().get(0).journalId()).isEqualTo("j1");
        assertThat(response.summary()).containsEntry("POSTED", 1L);
        verify(audit).record(eq("ops"), eq(DomainEnums.AuditAction.WALLET_POSTING_REPLAYED),
                eq(DomainEnums.AuditEntityType.PROFILE), eq("p1"), anyString());
    }

    @Test
    void replayingAnAlreadyPostedCollectionIsANoOpAndNotAudited() {
        visibleCollection(agentFee("CASH - x - collected by agent agent-9", DomainEnums.PaymentStatus.PENDING));
        when(cashLedger.post(anyString(), anyString(), any(), anyString()))
                .thenReturn(new WalletJournal("j1", "OFFLINE_COLLECTION", Money.of(new BigDecimal("500.00"), "INR"), true));

        WalletReplayResponse response = service.replay("ops", collections(false, "p1"));

        assertThat(response.items().get(0).status()).isEqualTo(Status.ALREADY_POSTED);
        verify(audit, never()).record(anyString(), any(), any(), anyString(), anyString());
    }

    @Test
    void sameIdListedTwiceIsPostedOnce() {
        visibleCollection(agentFee("CASH - x - collected by agent a", DomainEnums.PaymentStatus.PENDING));
        when(cashLedger.post(anyString(), anyString(), any(), anyString()))
                .thenReturn(new WalletJournal("j1", "OFFLINE_COLLECTION", Money.of(new BigDecimal("500.00"), "INR"), false));

        WalletReplayResponse response = service.replay("ops", collections(false, "p1", "p1"));

        assertThat(response.items()).hasSize(1);
    }

    @Test
    void idempotencyConflictIsReportedNotRetried() {
        visibleCollection(agentFee("CASH - x - collected by agent a", DomainEnums.PaymentStatus.SUCCEEDED));
        when(cashLedger.post(anyString(), anyString(), any(), anyString()))
                .thenThrow(new WalletRequestRejectedException(409, "IDEMPOTENCY_CONFLICT", "different request"));

        WalletReplayResponse response = service.replay("ops", collections(false, "p1"));

        assertThat(response.items().get(0).status()).isEqualTo(Status.CONFLICT);
        assertThat(response.items().get(0).detail()).contains("Ops already settled");
        verify(audit, never()).record(anyString(), any(), any(), anyString(), anyString());
    }

    @Test
    void walletOutageFailsTheItemButNotTheBatch() {
        when(visibility.callerCanSeeProfileId(anyString())).thenReturn(true);
        PaymentTransaction fee = agentFee("CASH - x - collected by agent a", DomainEnums.PaymentStatus.PENDING);
        when(payments.findByProfileIdOrderByCreatedAtDesc(anyString())).thenReturn(List.of(fee));
        when(cashLedger.post(anyString(), eq("p1"), any(), anyString())).thenThrow(new WalletUnavailableException("down", null));
        when(cashLedger.post(anyString(), eq("p2"), any(), anyString()))
                .thenReturn(new WalletJournal("j2", "OFFLINE_COLLECTION", Money.of(new BigDecimal("500.00"), "INR"), false));

        WalletReplayResponse response = service.replay("ops", collections(false, "p1", "p2"));

        assertThat(response.items()).extracting(i -> i.status()).containsExactly(Status.FAILED, Status.POSTED);
    }

    @Test
    void feesPaidToTheTeamAndForeignProfilesAreSkipped() {
        when(visibility.callerCanSeeProfileId("p1")).thenReturn(true);
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1"))
                .thenReturn(List.of(agentFee("paid to the team; confirmed by ops: x", DomainEnums.PaymentStatus.SUCCEEDED)));
        when(visibility.callerCanSeeProfileId("p2")).thenReturn(false);

        WalletReplayResponse response = service.replay("ops", collections(false, "p1", "p2"));

        assertThat(response.items()).extracting(i -> i.status()).containsExactly(Status.SKIPPED, Status.SKIPPED);
        verify(cashLedger, never()).post(any(), any(), any(), any());
    }

    @Test
    void aCollectionBookedAsAnOfflineSaleIsNeverReplayedTheOldWay() {
        when(visibility.callerCanSeeProfileId("p1")).thenReturn(true);
        when(cashLedger.postedAsSale("p1")).thenReturn(true);

        WalletReplayResponse response = service.replay("ops", collections(false, "p1"));

        assertThat(response.items()).singleElement().satisfies(item -> {
            assertThat(item.status()).isEqualTo(Status.SKIPPED);
            assertThat(item.detail()).contains("OFFLINE sale");
        });
        // one collection, one journal: the old OFFLINE_COLLECTION is not posted next to the sale
        verify(cashLedger, never()).post(any(), any(), any(), any());
        verifyNoInteractions(audit);
    }

    @Test
    void emptyOrOversizedRequestsAreRefused() {
        assertThatThrownBy(() -> service.replay("ops", new WalletReplayRequest(true, null, null)))
                .isInstanceOf(InvalidCustomerActivationException.class);
        String[] many = new String[51];
        java.util.Arrays.fill(many, "x");
        assertThatThrownBy(() -> service.replay("ops", collections(true, many)))
                .isInstanceOf(InvalidCustomerActivationException.class);
    }

    private void activeCustomer() {
        when(users.findById("c1")).thenReturn(Optional.of(User.builder().id("c1")
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build()));
        when(visibility.callerCanSeeUser("c1")).thenReturn(true);
    }

    @Test
    void agentReferralUsesTheActivationKeyAndIsPostedThroughTheOriginalPath() {
        activeCustomer();
        Referral referral = Referral.builder().id("r1").agentUserId("ag").referredUserId("c1").build();
        when(referrals.findByReferredUserId("c1")).thenReturn(List.of(referral));
        when(rewards.replay("ops", referral)).thenReturn(Optional.of(new ReferralRewardService.Paid(300,
                new WalletJournal("j9", "AGENT_COMMISSION", Money.of(new BigDecimal("300.00"), "INR"), false))));

        WalletReplayResponse response = service.replay("ops",
                new WalletReplayRequest(false, null, List.of("c1")));

        assertThat(response.items().get(0).idempotencyKey()).isEqualTo("MATRIMONY:ACTIVATION:c1");
        assertThat(response.items().get(0).status()).isEqualTo(Status.POSTED);
        verify(audit).record(eq("ops"), eq(DomainEnums.AuditAction.WALLET_POSTING_REPLAYED),
                eq(DomainEnums.AuditEntityType.USER), eq("r1"), anyString());
    }

    @Test
    void customerReferralDryRunShowsTheReferralKeyAndAmountAndSkipsWhenSwitchedOff() {
        activeCustomer();
        Referral referral = Referral.builder().id("r2").referrerProfileId("pp").referredUserId("c1").build();
        when(referrals.findByReferredUserId("c1")).thenReturn(List.of(referral));
        when(settings.customerReferralRewardCredits()).thenReturn(2, 0);

        WalletReplayRequest dry = new WalletReplayRequest(true, null, List.of("c1"));
        WalletReplayResponse first = service.replay("ops", dry);
        WalletReplayResponse off = service.replay("ops", dry);

        assertThat(first.items().get(0).idempotencyKey()).isEqualTo("MATRIMONY:REFERRAL:r2");
        assertThat(first.items().get(0).call()).contains("amount=20.00");
        assertThat(off.items().get(0).status()).isEqualTo(Status.SKIPPED);
        verifyNoInteractions(rewards, audit);
    }

    @Test
    void alreadyRewardedInactiveOrUnknownCustomersAreSkipped() {
        when(users.findById("c1")).thenReturn(Optional.of(User.builder().id("c1")
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build()));
        when(visibility.callerCanSeeUser("c1")).thenReturn(true);
        when(referrals.findByReferredUserId("c1")).thenReturn(List.of(
                Referral.builder().id("r1").agentUserId("ag").referredUserId("c1").rewardCredits(0).build()));
        when(users.findById("c2")).thenReturn(Optional.of(User.builder().id("c2")
                .accountStatus(DomainEnums.AccountStatus.DEACTIVATED).build()));
        when(visibility.callerCanSeeUser("c2")).thenReturn(true);
        when(users.findById("c3")).thenReturn(Optional.empty());

        WalletReplayResponse response = service.replay("ops",
                new WalletReplayRequest(false, null, List.of("c1", "c2", "c3")));

        assertThat(response.items()).extracting(i -> i.status())
                .containsExactly(Status.SKIPPED, Status.SKIPPED, Status.SKIPPED);
        verifyNoInteractions(rewards);
    }

    @Test
    void rewardPathReportingNothingOwedIsSkipped() {
        activeCustomer();
        Referral referral = Referral.builder().id("r2").referrerProfileId("pp").referredUserId("c1").build();
        when(referrals.findByReferredUserId("c1")).thenReturn(List.of(referral));
        when(settings.customerReferralRewardCredits()).thenReturn(1);
        when(rewards.replay("ops", referral)).thenReturn(Optional.empty());

        WalletReplayResponse response = service.replay("ops", new WalletReplayRequest(false, null, List.of("c1")));

        assertThat(response.items().get(0).status()).isEqualTo(Status.SKIPPED);
    }
}
