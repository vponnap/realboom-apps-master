package com.matrimonial.api.service.interest;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.InterestResponse;
import com.matrimonial.api.dto.SendInterestRequest;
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
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Interest lifecycle: PENDING -> ACCEPTED/DECLINED, or withdrawn while still PENDING.
 * If both sides express interest independently (a reverse PENDING already exists when
 * the second side sends theirs), both are auto-accepted as a mutual match rather than
 * left as two separate PENDING rows requiring an extra explicit accept.
 */
@Service
@RequiredArgsConstructor
public class InterestService {

    private final InterestRepository interestRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ProfileVisibilityService profileVisibilityService;
    private final LocalizationService localizationService;
    private final MutualMatchService mutualMatchService;
    private final SubscriptionService subscriptionService;
    private final WalletCreditService walletCreditService;
    private final OperationalSettingsService operationalSettingsService;
    private final AccountActivationGuard accountActivationGuard;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver engagementPolicies;
    private final com.matrimonial.api.service.engagement.AgentRequestService agentRequests;

    public InterestResponse sendInterest(String senderUserId, SendInterestRequest request) {
        accountActivationGuard.requireActivated(senderUserId);
        // Agent-led organization: "send interest" asks the customer's agent; nothing is sent to the other customer and no credit is spent.
        if (engagementPolicies.forUser(senderUserId).agentLed()) {
            return agentRequests.requestAsInterest(senderUserId, request.getReceiverProfileId());
        }
        Profile sender = profileService.findOwnProfileOrThrow(senderUserId);
        boolean paidSend = needsExtraInterestCredit(sender.getId());
        String receiverProfileId = request.getReceiverProfileId();

        if (sender.getId().equals(receiverProfileId)) {
            throw new InvalidInterestException("You cannot send an interest to yourself");
        }
        Profile receiver = profileRepository.findById(receiverProfileId).orElseThrow(ProfileNotFoundException::new);
        if (receiver.getReviewStatus() != DomainEnums.ReviewStatus.APPROVED || !organizationVisibility.canSee(senderUserId, receiver)) {
            // Not found, not "pending"/"rejected" - don't leak that an under-review profile exists. The same goes for another organization's.
            throw new ProfileNotFoundException();
        }
        if (profileVisibilityService.isBlocked(sender.getId(), receiverProfileId)) {
            throw new ProfileNotFoundException();
        }
        // The sender may be self-service while the receiver is agent-led (a hybrid organization): introductions to an agent-led
        // customer go through the agents, never straight to the customer.
        if (engagementPolicies.forPair(senderUserId, receiver.getUserId()).agentLed()) {
            throw new com.matrimonial.api.exception.AgentLedEngagementException();
        }

        Instant now = Instant.now();

        // A prior DECLINED interest from this same sender to this same receiver can be
        // re-sent once app.interest.resend-cooldown-days has passed since it was declined -
        // any other existing status (PENDING/ACCEPTED) still blocks outright. The existing
        // row is reused (reset to PENDING below) rather than creating a second row, since
        // every other lookup in this class assumes at most one row per sender+receiver pair.
        Optional<Interest> existingForward = interestRepository.findBySenderProfileIdAndReceiverProfileId(sender.getId(), receiverProfileId);
        existingForward.ifPresent(existing -> {
            if (!isResendAllowed(existing, now)) {
                throw new DuplicateInterestException();
            }
        });

        // Past the free daily cap one send is paid from the sender's RealBoom wallet - charged only now that every
        // check has passed, refunded if the writes below fail. Key: sender + receiver + UTC day, so a retry of this
        // send never charges twice.
        Interest saved;
        if (paidSend) {
            String discriminator = receiverProfileId + ":" + LocalDate.ofInstant(now, ZoneOffset.UTC);
            try {
                saved = walletCreditService.spend(senderUserId, CreditAction.EXTRA_INTEREST, receiverProfileId,
                        discriminator, () -> persistInterest(sender.getId(), receiverProfileId, existingForward, now));
            } catch (InsufficientCreditsException e) {
                throw new DailyInterestLimitExceededException();
            }
        } else {
            saved = persistInterest(sender.getId(), receiverProfileId, existingForward, now);
        }
        DomainEnums.InterestStatus status = saved.getStatus();

        if (status == DomainEnums.InterestStatus.ACCEPTED) {
            mutualMatchService.createOrReactivate(sender.getId(), receiverProfileId, saved.getId());
            notificationService.sendPush(sender.getUserId(), DomainEnums.NotificationType.NEW_MATCH,
                    localizationService.message(sender.getUserId(), "push.newMatch.title"),
                    localizationService.message(sender.getUserId(), "push.newMatch.body", receiver.getFullName()),
                    Map.of("interestId", saved.getId(), "profileId", receiver.getId(), "fullName", receiver.getFullName()));
            notificationService.sendPush(receiver.getUserId(), DomainEnums.NotificationType.NEW_MATCH,
                    localizationService.message(receiver.getUserId(), "push.newMatch.title"),
                    localizationService.message(receiver.getUserId(), "push.newMatch.body", sender.getFullName()),
                    Map.of("interestId", saved.getId(), "profileId", sender.getId(), "fullName", sender.getFullName()));
        } else {
            notificationService.sendPush(receiver.getUserId(), DomainEnums.NotificationType.NEW_INTEREST,
                    localizationService.message(receiver.getUserId(), "push.newInterest.title"),
                    localizationService.message(receiver.getUserId(), "push.newInterest.body", sender.getFullName()),
                    Map.of("interestId", saved.getId(), "profileId", sender.getId(), "fullName", sender.getFullName()));
        }

        return toResponse(saved, sender, receiver);
    }

    public InterestResponse acceptInterest(String userId, String interestId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Interest interest = findInterestOrThrow(interestId);

        if (!interest.getReceiverProfileId().equals(viewer.getId())) {
            throw new InterestAccessDeniedException("Only the receiver can accept this interest", "INTEREST_ACCESS_DENIED.acceptNotReceiver");
        }
        if (interest.getStatus() != DomainEnums.InterestStatus.PENDING) {
            throw new InvalidInterestStateException("Only a pending interest can be accepted", "INVALID_INTEREST_STATE.notPendingAccept");
        }

        interest.setStatus(DomainEnums.InterestStatus.ACCEPTED);
        interest.setUpdatedAt(Instant.now());
        Interest saved = interestRepository.save(interest);
        mutualMatchService.createOrReactivate(interest.getSenderProfileId(), interest.getReceiverProfileId(), saved.getId());

        Profile sender = profileRepository.findById(interest.getSenderProfileId()).orElse(null);
        if (sender != null) {
            notificationService.sendPush(sender.getUserId(), DomainEnums.NotificationType.INTEREST_ACCEPTED,
                    localizationService.message(sender.getUserId(), "push.interestAccepted.title"),
                    localizationService.message(sender.getUserId(), "push.interestAccepted.body", viewer.getFullName()),
                    Map.of("interestId", saved.getId(), "profileId", viewer.getId(), "fullName", viewer.getFullName()));
        }

        return toResponseWithNames(saved);
    }

    public InterestResponse declineInterest(String userId, String interestId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Interest interest = findInterestOrThrow(interestId);

        if (!interest.getReceiverProfileId().equals(viewer.getId())) {
            throw new InterestAccessDeniedException("Only the receiver can decline this interest", "INTEREST_ACCESS_DENIED.declineNotReceiver");
        }
        if (interest.getStatus() != DomainEnums.InterestStatus.PENDING) {
            throw new InvalidInterestStateException("Only a pending interest can be declined", "INVALID_INTEREST_STATE.notPendingDecline");
        }

        interest.setStatus(DomainEnums.InterestStatus.DECLINED);
        interest.setUpdatedAt(Instant.now());
        return toResponseWithNames(interestRepository.save(interest));
    }

    public void withdrawInterest(String userId, String interestId) {
        // Agent-led organization: "sent interests" are requests to the agent; the id may be one of those.
        if (interestRepository.findById(interestId).isEmpty() && engagementPolicies.forUser(userId).agentLed()) {
            agentRequests.withdraw(userId, interestId);
            return;
        }
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Interest interest = findInterestOrThrow(interestId);

        if (!interest.getSenderProfileId().equals(viewer.getId())) {
            throw new InterestAccessDeniedException("Only the sender can withdraw this interest", "INTEREST_ACCESS_DENIED.withdrawNotSender");
        }
        if (interest.getStatus() != DomainEnums.InterestStatus.PENDING) {
            throw new InvalidInterestStateException("Only a pending interest can be withdrawn", "INVALID_INTEREST_STATE.notPendingWithdraw");
        }

        interestRepository.deleteById(interestId);
    }

    public List<InterestResponse> listReceived(String userId, DomainEnums.InterestStatus statusFilter) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        return interestRepository.findByReceiverProfileId(viewer.getId()).stream()
                .filter(i -> statusFilter == null || i.getStatus() == statusFilter)
                .map(this::toResponseWithNames)
                .toList();
    }

    /** Same underlying fetch as listReceived - bounded by how many interests a user has ever received. */
    public Page<InterestResponse> listReceivedPage(String userId, DomainEnums.InterestStatus statusFilter, Pageable pageable) {
        return InMemoryPaginator.paginate(listReceived(userId, statusFilter), pageable,
                Comparator.comparing(InterestResponse::getCreatedAt).reversed());
    }

    public List<InterestResponse> listSent(String userId, DomainEnums.InterestStatus statusFilter) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        return interestRepository.findBySenderProfileId(viewer.getId()).stream()
                .filter(i -> statusFilter == null || i.getStatus() == statusFilter)
                .map(this::toResponseWithNames)
                .toList();
    }

    /** Same underlying fetch as listSent - bounded by how many interests a user has ever sent. */
    public Page<InterestResponse> listSentPage(String userId, DomainEnums.InterestStatus statusFilter, Pageable pageable) {
        List<InterestResponse> sent = new java.util.ArrayList<>(listSent(userId, statusFilter));
        if (engagementPolicies.forUser(userId).agentLed()) {
            agentRequests.sentAsInterests(userId).stream().filter(r -> statusFilter == null || r.getStatus() == statusFilter).forEach(sent::add);
        }
        return InMemoryPaginator.paginate(sent, pageable, Comparator.comparing(InterestResponse::getCreatedAt).reversed());
    }

    public Optional<InterestResponse> getInterestWith(String userId, String otherProfileId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Optional<Interest> forward = interestRepository.findBySenderProfileIdAndReceiverProfileId(viewer.getId(), otherProfileId);
        Optional<Interest> reverse = interestRepository.findBySenderProfileIdAndReceiverProfileId(otherProfileId, viewer.getId());
        Optional<InterestResponse> interest = forward.or(() -> reverse).map(this::toResponseWithNames);
        if (interest.isPresent() || !engagementPolicies.forUser(userId).agentLed()) {
            return interest;
        }
        return agentRequests.withAsInterest(userId, otherProfileId);
    }

    private Interest findInterestOrThrow(String interestId) {
        return interestRepository.findById(interestId).orElseThrow(InterestNotFoundException::new);
    }

    /** The writes a send consists of: accept a pending reverse interest (mutual) and save this one. */
    private Interest persistInterest(String senderProfileId, String receiverProfileId, Optional<Interest> existingForward,
                                     Instant now) {
        Optional<Interest> reverse = interestRepository.findBySenderProfileIdAndReceiverProfileId(receiverProfileId, senderProfileId);
        DomainEnums.InterestStatus status = DomainEnums.InterestStatus.PENDING;

        if (reverse.isPresent() && reverse.get().getStatus() == DomainEnums.InterestStatus.PENDING) {
            Interest reverseInterest = reverse.get();
            reverseInterest.setStatus(DomainEnums.InterestStatus.ACCEPTED);
            reverseInterest.setUpdatedAt(now);
            interestRepository.save(reverseInterest);
            status = DomainEnums.InterestStatus.ACCEPTED;
        }

        Interest interest = existingForward.orElseGet(() -> Interest.builder()
                .senderProfileId(senderProfileId)
                .receiverProfileId(receiverProfileId)
                .createdAt(now)
                .build());
        interest.setStatus(status);
        interest.setUpdatedAt(now);

        return interestRepository.save(interest);
    }

    /**
     * DECLINED can resend once the cooldown since it was declined has passed. ACCEPTED can
     * only resend if the resulting MutualMatch has since been unmatched, and only once the
     * same cooldown has passed since the unmatch (not since the original accept) - otherwise
     * unmatching would be a dead end with no way to ever reconnect. PENDING never resends.
     */
    private boolean isResendAllowed(Interest existing, Instant now) {
        if (existing.getStatus() == DomainEnums.InterestStatus.DECLINED) {
            return cooldownElapsed(existing.getUpdatedAt(), now);
        }
        if (existing.getStatus() == DomainEnums.InterestStatus.ACCEPTED) {
            return mutualMatchService.findBetween(existing.getSenderProfileId(), existing.getReceiverProfileId())
                    .filter(match -> match.getStatus() == DomainEnums.MutualMatchStatus.UNMATCHED)
                    .map(match -> cooldownElapsed(match.getUnmatchedAt(), now))
                    .orElse(false);
        }
        return false;
    }

    private boolean cooldownElapsed(Instant since, Instant now) {
        Instant cooldownEnd = since.plus(Duration.ofDays(operationalSettingsService.interestResendCooldownDays()));
        return !now.isBefore(cooldownEnd);
    }

    /**
     * Free accounts get OperationalSettingsService.interestFreeDailyLimit() sends per rolling 24h; an active
     * subscriber is unlimited; past the cap without a subscription, each send costs the configured
     * extra-interest price from the sender's RealBoom wallet (exactly one more send, not a higher limit).
     *
     * @return whether this send must be paid for
     */
    private boolean needsExtraInterestCredit(String senderProfileId) {
        if (subscriptionService.hasUnlimitedInterests(senderProfileId)) {
            return false;
        }
        long sentToday = interestRepository.countBySenderProfileIdAndCreatedAtAfter(
                senderProfileId, Instant.now().minus(1, ChronoUnit.DAYS));
        return sentToday >= operationalSettingsService.interestFreeDailyLimit();
    }

    private InterestResponse toResponseWithNames(Interest interest) {
        Profile sender = profileRepository.findById(interest.getSenderProfileId()).orElse(null);
        Profile receiver = profileRepository.findById(interest.getReceiverProfileId()).orElse(null);
        return toResponse(interest, sender, receiver);
    }

    /** First photo id, or null when the profile has none - mirrors FavoriteService. */
    private static String primaryPhotoId(Profile profile) {
        return profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty()
                ? null
                : profile.getPhotoIds().get(0);
    }

    private InterestResponse toResponse(Interest interest, Profile sender, Profile receiver) {
        return InterestResponse.builder()
                .id(interest.getId())
                .senderProfileId(interest.getSenderProfileId())
                .senderFullName(sender != null ? sender.getFullName() : null)
                .senderPrimaryPhotoId(primaryPhotoId(sender))
                .receiverProfileId(interest.getReceiverProfileId())
                .receiverFullName(receiver != null ? receiver.getFullName() : null)
                .receiverPrimaryPhotoId(primaryPhotoId(receiver))
                .status(interest.getStatus())
                .createdAt(interest.getCreatedAt())
                .updatedAt(interest.getUpdatedAt())
                .messagingAllowed(isMessagingAllowed(interest))
                .build();
    }

    /**
     * One MutualMatch lookup per row. Only ACCEPTED interests can lead anywhere, so every
     * other status short-circuits without touching the database - and this app's interest
     * lists are a page at a time, not thousands. Same "low-traffic app, prefer the obvious
     * read" trade-off JwtAuthenticationFilter's per-request user lookup already makes.
     */
    private boolean isMessagingAllowed(Interest interest) {
        return interest.getStatus() == DomainEnums.InterestStatus.ACCEPTED
                && mutualMatchService.isActiveMatch(interest.getSenderProfileId(), interest.getReceiverProfileId());
    }
}
