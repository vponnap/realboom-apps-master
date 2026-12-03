package com.matrimonial.api.service.interest;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.InterestResponse;
import com.matrimonial.api.dto.SendInterestRequest;
import com.matrimonial.api.exception.AccountNotActivatedException;
import com.matrimonial.api.exception.DailyInterestLimitExceededException;
import com.matrimonial.api.exception.DuplicateInterestException;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.exception.InterestAccessDeniedException;
import com.matrimonial.api.exception.InterestNotFoundException;
import com.matrimonial.api.exception.InvalidInterestException;
import com.matrimonial.api.exception.InvalidInterestStateException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.account.AccountActivationGuard;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.payment.SubscriptionService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.matrimonial.api.service.wallet.CreditAction;
import com.matrimonial.api.service.wallet.WalletCreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InterestServiceTest {

    @Mock
    private InterestRepository interestRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    @Mock
    private LocalizationService localizationService;

    @Mock
    private MutualMatchService mutualMatchService;

    @Mock
    private SubscriptionService subscriptionService;

    @Mock
    private WalletCreditService walletCreditService;

    @Mock
    private OperationalSettingsService operationalSettingsService;

    @Mock
    private AccountActivationGuard accountActivationGuard;

    private InterestService interestService;

    @Mock
    private com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(organizationVisibility.canSee(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(organizationVisibility.sameOrganization(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        lenient().when(localizationService.message(anyString(), anyString())).thenReturn("translated");
        lenient().when(localizationService.message(anyString(), anyString(), any())).thenReturn("translated");
        lenient().when(operationalSettingsService.interestResendCooldownDays()).thenReturn(90);
        lenient().when(operationalSettingsService.interestFreeDailyLimit()).thenReturn(5);
        lenient().when(subscriptionService.hasUnlimitedInterests(anyString())).thenReturn(false);
        lenient().when(interestRepository.countBySenderProfileIdAndCreatedAtAfter(anyString(), any())).thenReturn(0L);
        interestService = new InterestService(interestRepository, profileRepository, profileService, notificationService, profileVisibilityService, localizationService, mutualMatchService, subscriptionService, walletCreditService, operationalSettingsService, accountActivationGuard, organizationVisibility,
                org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver.class, inv -> com.matrimonial.api.service.engagement.EngagementPolicy.selfService(null)),
                org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.AgentRequestService.class));
    }

    @Test
    void sendInterestIsRefusedBeforeAnyLookupWhenAccountIsNotActivated() {
        doThrow(new AccountNotActivatedException()).when(accountActivationGuard).requireActivated("user-1");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", new SendInterestRequest()))
                .isInstanceOf(AccountNotActivatedException.class);

        verifyNoInteractions(profileService, interestRepository);
    }

    private Profile profile(String id, String name) {
        return Profile.builder().id(id).userId("user-of-" + id).fullName(name).reviewStatus(DomainEnums.ReviewStatus.APPROVED).build();
    }

    @Test
    void sendInterestCreatesPendingWhenNoReverseExists() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1")).thenReturn(Optional.empty());
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> {
            Interest i = inv.getArgument(0);
            i.setId("interest-1");
            return i;
        });

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        InterestResponse response = interestService.sendInterest("user-1", request);

        assertThat(response.getStatus()).isEqualTo(DomainEnums.InterestStatus.PENDING);
        assertThat(response.getSenderFullName()).isEqualTo("Alice");
        assertThat(response.getReceiverFullName()).isEqualTo("Bob");
        verify(interestRepository).save(any(Interest.class));
        verify(notificationService).sendPush(eq("user-of-profile-2"), any(), anyString(), anyString(), any());
        verify(notificationService, never()).sendPush(eq("user-of-profile-1"), any(), anyString(), anyString(), any());
    }

    @Test
    void sendInterestAllowsUnlimitedForActiveSubscriberWithoutCheckingDailyCount() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(subscriptionService.hasUnlimitedInterests("profile-1")).thenReturn(true);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1")).thenReturn(Optional.empty());
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> {
            Interest i = inv.getArgument(0);
            i.setId("interest-1");
            return i;
        });

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        interestService.sendInterest("user-1", request);

        verify(interestRepository, never()).countBySenderProfileIdAndCreatedAtAfter(any(), any());
        verify(walletCreditService, never()).spend(anyString(), any(), anyString(), anyString(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendInterestChargesTheWalletWhenAtDailyLimitAndNotSubscribed() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(interestRepository.countBySenderProfileIdAndCreatedAtAfter(eq("profile-1"), any())).thenReturn(5L);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1")).thenReturn(Optional.empty());
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> {
            Interest i = inv.getArgument(0);
            i.setId("interest-1");
            return i;
        });

        String discriminator = "profile-2:" + java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.EXTRA_INTEREST), eq("profile-2"),
                eq(discriminator), any())).thenAnswer(inv -> ((java.util.function.Supplier<Object>) inv.getArgument(4)).get());

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        interestService.sendInterest("user-1", request);

        verify(walletCreditService).spend(eq("user-1"), eq(CreditAction.EXTRA_INTEREST), eq("profile-2"),
                eq(discriminator), any());
        verify(interestRepository).save(any(Interest.class));
    }

    @Test
    void sendInterestThrowsWhenAtDailyLimitAndNoCreditsAvailable() {
        Profile sender = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(interestRepository.countBySenderProfileIdAndCreatedAtAfter(eq("profile-1"), any())).thenReturn(5L);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(profile("profile-2", "Bob")));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.EXTRA_INTEREST), eq("profile-2"), anyString(), any()))
                .thenThrow(new InsufficientCreditsException());

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(DailyInterestLimitExceededException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestRejectsSelfSend() {
        Profile sender = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-1");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(InvalidInterestException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestRejectsWhenReceiverProfileMissing() {
        Profile sender = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-missing")).thenReturn(Optional.empty());

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-missing");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void sendInterestRejectsWhenReceiverNotApproved() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = Profile.builder().id("profile-2").fullName("Bob")
                .reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(ProfileNotFoundException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestRejectsWhenBlocked() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(profileVisibilityService.isBlocked("profile-1", "profile-2")).thenReturn(true);

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(ProfileNotFoundException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestRejectsDuplicateForwardInterest() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.of(Interest.builder().id("existing").status(DomainEnums.InterestStatus.PENDING).build()));

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(DuplicateInterestException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestRejectsResendWhenDeclinedWithinCooldown() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        Interest declined = Interest.builder().id("existing")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.DECLINED)
                .updatedAt(Instant.now().minus(10, ChronoUnit.DAYS)).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.of(declined));

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(DuplicateInterestException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestReusesRowAndSucceedsWhenDeclinedCooldownElapsed() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        Interest declined = Interest.builder().id("existing")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.DECLINED)
                .updatedAt(Instant.now().minus(91, ChronoUnit.DAYS)).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.of(declined));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1"))
                .thenReturn(Optional.empty());
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> inv.getArgument(0));

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        InterestResponse response = interestService.sendInterest("user-1", request);

        assertThat(response.getId()).isEqualTo("existing");
        assertThat(response.getStatus()).isEqualTo(DomainEnums.InterestStatus.PENDING);
        verify(interestRepository, times(1)).save(any(Interest.class));
    }

    @Test
    void sendInterestRejectsResendWhenAcceptedAndStillActiveMatch() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        Interest accepted = Interest.builder().id("existing")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.ACCEPTED)
                .updatedAt(Instant.now().minus(200, ChronoUnit.DAYS)).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.of(accepted));
        when(mutualMatchService.findBetween("profile-1", "profile-2")).thenReturn(Optional.empty());

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        assertThatThrownBy(() -> interestService.sendInterest("user-1", request))
                .isInstanceOf(DuplicateInterestException.class);

        verify(interestRepository, never()).save(any());
    }

    @Test
    void sendInterestReusesRowAndSucceedsWhenAcceptedButUnmatchedCooldownElapsed() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        Interest accepted = Interest.builder().id("existing")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.ACCEPTED)
                .updatedAt(Instant.now().minus(200, ChronoUnit.DAYS)).build();
        MutualMatch unmatched = MutualMatch.builder().id("match-1")
                .profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.UNMATCHED)
                .unmatchedAt(Instant.now().minus(91, ChronoUnit.DAYS)).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.of(accepted));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1"))
                .thenReturn(Optional.empty());
        when(mutualMatchService.findBetween("profile-1", "profile-2")).thenReturn(Optional.of(unmatched));
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> inv.getArgument(0));

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        InterestResponse response = interestService.sendInterest("user-1", request);

        assertThat(response.getId()).isEqualTo("existing");
        assertThat(response.getStatus()).isEqualTo(DomainEnums.InterestStatus.PENDING);
        verify(interestRepository, times(1)).save(any(Interest.class));
    }

    @Test
    void sendInterestAutoAcceptsBothWhenReversePendingExists() {
        Profile sender = profile("profile-1", "Alice");
        Profile receiver = profile("profile-2", "Bob");
        Interest reversePending = Interest.builder().id("interest-reverse")
                .senderProfileId("profile-2").receiverProfileId("profile-1")
                .status(DomainEnums.InterestStatus.PENDING).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1")).thenReturn(Optional.of(reversePending));
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> {
            Interest i = inv.getArgument(0);
            if (i.getId() == null) {
                i.setId("interest-forward");
            }
            return i;
        });

        SendInterestRequest request = new SendInterestRequest();
        request.setReceiverProfileId("profile-2");

        InterestResponse response = interestService.sendInterest("user-1", request);

        assertThat(response.getStatus()).isEqualTo(DomainEnums.InterestStatus.ACCEPTED);
        assertThat(reversePending.getStatus()).isEqualTo(DomainEnums.InterestStatus.ACCEPTED);

        ArgumentCaptor<Interest> captor = ArgumentCaptor.forClass(Interest.class);
        verify(interestRepository, times(2)).save(captor.capture());
        verify(mutualMatchService).createOrReactivate(eq("profile-1"), eq("profile-2"), anyString());
        verify(notificationService).sendPush(eq("user-of-profile-1"), any(), anyString(), anyString(), any());
        verify(notificationService).sendPush(eq("user-of-profile-2"), any(), anyString(), anyString(), any());
    }

    @Test
    void acceptInterestSucceedsForReceiverOnPending() {
        Profile receiverProfile = profile("profile-2", "Bob");
        Interest pending = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.PENDING).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(receiverProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(pending));
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> {
            Interest i = inv.getArgument(0);
            i.setId("interest-1");
            return i;
        });
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile("profile-1", "Alice")));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiverProfile));

        InterestResponse response = interestService.acceptInterest("user-2", "interest-1");

        assertThat(response.getStatus()).isEqualTo(DomainEnums.InterestStatus.ACCEPTED);
        verify(mutualMatchService).createOrReactivate(eq("profile-1"), eq("profile-2"), anyString());
        verify(notificationService).sendPush(eq("user-of-profile-1"), any(), anyString(), anyString(), any());
    }

    @Test
    void acceptInterestRejectsWhenActorIsNotReceiver() {
        Profile wrongProfile = profile("profile-3", "Eve");
        Interest pending = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.PENDING).build();

        when(profileService.findOwnProfileOrThrow("user-3")).thenReturn(wrongProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> interestService.acceptInterest("user-3", "interest-1"))
                .isInstanceOf(InterestAccessDeniedException.class);
    }

    @Test
    void acceptInterestRejectsWhenNotPending() {
        Profile receiverProfile = profile("profile-2", "Bob");
        Interest declined = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.DECLINED).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(receiverProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(declined));

        assertThatThrownBy(() -> interestService.acceptInterest("user-2", "interest-1"))
                .isInstanceOf(InvalidInterestStateException.class);
    }

    @Test
    void acceptInterestThrowsWhenInterestMissing() {
        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(profile("profile-2", "Bob"));
        when(interestRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interestService.acceptInterest("user-2", "missing"))
                .isInstanceOf(InterestNotFoundException.class);
    }

    @Test
    void declineInterestSucceedsForReceiverOnPending() {
        Profile receiverProfile = profile("profile-2", "Bob");
        Interest pending = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.PENDING).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(receiverProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(pending));
        when(interestRepository.save(any(Interest.class))).thenAnswer(inv -> {
            Interest i = inv.getArgument(0);
            i.setId("interest-1");
            return i;
        });
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile("profile-1", "Alice")));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiverProfile));

        InterestResponse response = interestService.declineInterest("user-2", "interest-1");

        assertThat(response.getStatus()).isEqualTo(DomainEnums.InterestStatus.DECLINED);
    }

    @Test
    void withdrawInterestSucceedsForSenderOnPending() {
        Profile senderProfile = profile("profile-1", "Alice");
        Interest pending = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.PENDING).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(senderProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(pending));

        interestService.withdrawInterest("user-1", "interest-1");

        verify(interestRepository).deleteById("interest-1");
    }

    @Test
    void withdrawInterestRejectsWhenActorIsNotSender() {
        Profile wrongProfile = profile("profile-2", "Bob");
        Interest pending = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.PENDING).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(wrongProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> interestService.withdrawInterest("user-2", "interest-1"))
                .isInstanceOf(InterestAccessDeniedException.class);

        verify(interestRepository, never()).deleteById(any());
    }

    @Test
    void withdrawInterestRejectsWhenAlreadyAccepted() {
        Profile senderProfile = profile("profile-1", "Alice");
        Interest accepted = Interest.builder().id("interest-1")
                .senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.ACCEPTED).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(senderProfile);
        when(interestRepository.findById("interest-1")).thenReturn(Optional.of(accepted));

        assertThatThrownBy(() -> interestService.withdrawInterest("user-1", "interest-1"))
                .isInstanceOf(InvalidInterestStateException.class);
    }

    @Test
    void listReceivedFiltersByStatus() {
        Profile viewer = profile("profile-2", "Bob");
        Interest pending = Interest.builder().id("i1").senderProfileId("profile-1").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.PENDING).build();
        Interest declined = Interest.builder().id("i2").senderProfileId("profile-3").receiverProfileId("profile-2")
                .status(DomainEnums.InterestStatus.DECLINED).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(viewer);
        when(interestRepository.findByReceiverProfileId("profile-2")).thenReturn(List.of(pending, declined));

        List<InterestResponse> results = interestService.listReceived("user-2", DomainEnums.InterestStatus.PENDING);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getStatus()).isEqualTo(DomainEnums.InterestStatus.PENDING);
    }

    @Test
    void getInterestWithReturnsEmptyWhenNoneExists() {
        Profile viewer = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(interestRepository.findBySenderProfileIdAndReceiverProfileId("profile-2", "profile-1")).thenReturn(Optional.empty());

        Optional<InterestResponse> result = interestService.getInterestWith("user-1", "profile-2");

        assertThat(result).isEmpty();
    }
}
