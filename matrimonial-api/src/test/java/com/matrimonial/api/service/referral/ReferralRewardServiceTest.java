package com.matrimonial.api.service.referral;



import java.math.BigDecimal;
import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.exception.WalletUnavailableException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.ops.AuditLogService;
import com.matrimonial.api.service.sales.MatrimonyActivationCommissionService;
import com.matrimonial.api.service.sales.MatrimonyActivationCommissionService.Outcome;
import com.matrimonial.api.service.wallet.WalletCreditService;
import com.matrimonial.api.service.wallet.WalletJournal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Referral rewards are paid in the RealBoom wallet: grants for customers, link + activation commission for agents. */
@ExtendWith(MockitoExtension.class)
class ReferralRewardServiceTest {

    @Mock
    private ReferralRepository referralRepository;
    @Mock
    private ProfileRepository profileRepository;
    @Mock
    private OperationalSettingsService operationalSettingsService;
    @Mock
    private WalletCreditService walletCreditService;
    @Mock
    private MatrimonyActivationCommissionService activationCommission;
    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private ReferralRewardService service;

    @Test
    void agentReferralPostsTheActivationToTheFranchiseLedgerOnceAndNeverCallsTheWallet() {
        Referral fresh = Referral.builder().id("ref-1").agentUserId("agent-1").referredUserId("cust-1").build();
        Referral alreadyPaid = Referral.builder().id("ref-0").agentUserId("agent-1").referredUserId("cust-1").rewardCredits(5).build();
        when(referralRepository.findByReferredUserId("cust-1")).thenReturn(List.of(fresh, alreadyPaid));
        when(activationCommission.post("agent-1", "cust-1")).thenReturn(Outcome.POSTED);

        int paid = service.rewardFor("ops-1", "cust-1");

        assertThat(paid).isZero();
        assertThat(fresh.getRewardCredits()).isZero();
        verify(activationCommission, times(1)).post("agent-1", "cust-1");
        verify(referralRepository, times(1)).save(any(Referral.class));
        verifyNoInteractions(walletCreditService);
    }

    @Test
    void agentReferralWithNothingOwedIsMarkedRewardedSoItIsNotRetriedForEver() {
        Referral fresh = Referral.builder().id("ref-1").agentUserId("agent-1").referredUserId("cust-1").build();
        when(referralRepository.findByReferredUserId("cust-1")).thenReturn(List.of(fresh));
        when(activationCommission.post("agent-1", "cust-1")).thenReturn(Outcome.NOT_APPLICABLE);

        assertThat(service.rewardFor("ops-1", "cust-1")).isZero();
        assertThat(fresh.getRewardCredits()).isZero();
    }

    @Test
    void agentActivationCommissionSwitchedOffLeavesTheReferralOpen() {
        Referral fresh = Referral.builder().id("ref-1").agentUserId("agent-1").referredUserId("cust-1").build();
        when(referralRepository.findByReferredUserId("cust-1")).thenReturn(List.of(fresh));
        when(activationCommission.post("agent-1", "cust-1")).thenReturn(Outcome.OFF);

        assertThat(service.rewardFor("ops-1", "cust-1")).isZero();

        assertThat(fresh.getRewardCredits()).isNull();
        verify(referralRepository, never()).save(any());
        assertThat(service.replay("ops-1", fresh)).isEmpty();
    }

    @Test
    void referringCustomerGetsAWalletGrantKeyedByTheReferral() {
        Referral referral = Referral.builder().id("ref-7").referrerProfileId("profile-9").referredUserId("cust-1").build();
        when(referralRepository.findByReferredUserId("cust-1")).thenReturn(List.of(referral));
        when(operationalSettingsService.customerReferralRewardCredits()).thenReturn(2);
        when(profileRepository.findById("profile-9")).thenReturn(Optional.of(Profile.builder().id("profile-9").userId("user-9").build()));
        when(walletCreditService.grantReferralReward("user-9", "ref-7", 2))
                .thenReturn(new WalletJournal("j-2", "ADMIN_GRANT", Money.of(new BigDecimal("20.00"), "INR"), false));

        int agentCredits = service.rewardFor("ops-1", "cust-1");

        assertThat(agentCredits).isZero();
        assertThat(referral.getRewardCredits()).isEqualTo(2);
        verify(walletCreditService).grantReferralReward("user-9", "ref-7", 2);
    }

    @Test
    void customerRewardSwitchedOffPaysNothingAndLeavesTheReferralOpen() {
        Referral referral = Referral.builder().id("ref-7").referrerProfileId("profile-9").referredUserId("cust-1").build();
        when(referralRepository.findByReferredUserId("cust-1")).thenReturn(List.of(referral));
        when(operationalSettingsService.customerReferralRewardCredits()).thenReturn(0);

        service.rewardFor("ops-1", "cust-1");

        assertThat(referral.getRewardCredits()).isNull();
        verify(walletCreditService, never()).grantReferralReward(anyString(), anyString(), anyInt());
        verify(referralRepository, never()).save(any());
    }

    /** Must-not-lose: a wallet failure leaves the referral unrewarded (replayable) and does not fail the activation. */
    @Test
    void walletFailureLeavesTheReferralUnrewardedAndCarriesOn() {
        Referral agentReferral = Referral.builder().id("ref-1").agentUserId("agent-1").referredUserId("cust-1").build();
        Referral customerReferral = Referral.builder().id("ref-7").referrerProfileId("profile-9").referredUserId("cust-1").build();
        when(referralRepository.findByReferredUserId("cust-1")).thenReturn(List.of(agentReferral, customerReferral));
        when(activationCommission.post("agent-1", "cust-1"))
                .thenThrow(new WalletUnavailableException("down", null));
        when(operationalSettingsService.customerReferralRewardCredits()).thenReturn(1);
        when(profileRepository.findById("profile-9")).thenReturn(Optional.of(Profile.builder().id("profile-9").userId("user-9").build()));
        when(walletCreditService.grantReferralReward("user-9", "ref-7", 1))
                .thenReturn(new WalletJournal("j-2", "ADMIN_GRANT", Money.of(new BigDecimal("10.00"), "INR"), false));

        assertThat(service.rewardFor("ops-1", "cust-1")).isZero();

        assertThat(agentReferral.getRewardCredits()).isNull();
        assertThat(customerReferral.getRewardCredits()).isEqualTo(1);
        verify(referralRepository, times(1)).save(any(Referral.class));
    }

    @Test
    void replayPropagatesWalletFailuresAndLeavesTheReferralOpen() {
        Referral referral = Referral.builder().id("ref-1").agentUserId("agent-1").referredUserId("cust-1").build();
        when(activationCommission.post("agent-1", "cust-1"))
                .thenThrow(new WalletUnavailableException("down", null));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.replay("ops-1", referral))
                .isInstanceOf(WalletUnavailableException.class);

        assertThat(referral.getRewardCredits()).isNull();
        verify(referralRepository, never()).save(any());
    }

    @Test
    void replayReturnsTheWalletJournalAndMarksTheReferralSoASecondReplayIsANoOp() {
        Referral referral = Referral.builder().id("ref-7").referrerProfileId("profile-9").referredUserId("cust-1").build();
        when(operationalSettingsService.customerReferralRewardCredits()).thenReturn(1);
        when(profileRepository.findById("profile-9")).thenReturn(Optional.of(Profile.builder().id("profile-9").userId("user-9").build()));
        when(walletCreditService.grantReferralReward("user-9", "ref-7", 1))
                .thenReturn(new WalletJournal("j-2", "ADMIN_GRANT", Money.of(new BigDecimal("10.00"), "INR"), true));

        var first = service.replay("ops-1", referral);
        var second = service.replay("ops-1", referral);

        assertThat(first).isPresent();
        assertThat(first.get().journal().replayed()).isTrue();
        assertThat(second).isEmpty();
        verify(walletCreditService, times(1)).grantReferralReward("user-9", "ref-7", 1);
    }

    @Test
    void replayDoesNothingWhenRewardIsOffOrThereIsNoReferrer() {
        Referral off = Referral.builder().id("ref-7").referrerProfileId("profile-9").referredUserId("cust-1").build();
        when(operationalSettingsService.customerReferralRewardCredits()).thenReturn(0);
        Referral none = Referral.builder().id("ref-8").referredUserId("cust-1").build();

        assertThat(service.replay("ops-1", off)).isEmpty();
        assertThat(service.replay("ops-1", none)).isEmpty();
        verify(walletCreditService, never()).grantReferralReward(anyString(), anyString(), anyInt());
    }
}
