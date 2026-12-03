package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.SubscriptionHistoryResponse;
import com.matrimonial.api.repository.ContactRevealRepository;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileViewRepository;
import com.matrimonial.api.repository.SearchActivityRepository;
import com.matrimonial.api.repository.SubscriptionPlanRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The plans a member has had, with the payment behind each and what they used while it ran, for the member's own app and for Ops.
 * Usage is counted from the records the features already keep (contact reveals, interests, messages, profile views, favourites and
 * the premium-filter search notes) between the plan's start and its end, so nothing extra is written on each action.
 */
@Service
@RequiredArgsConstructor
public class SubscriptionHistoryService {

    private final ProfileService profileService;
    private final ProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final ContactRevealRepository contactRevealRepository;
    private final InterestRepository interestRepository;
    private final OrganizationVisibility organizationVisibility;
    private final Clock clock;
    private final MessageRepository messageRepository;
    private final ProfileViewRepository profileViewRepository;
    private final FavoriteRepository favoriteRepository;
    private final SearchActivityRepository searchActivityRepository;

    /** The signed-in member's own plans, newest first. */
    public List<SubscriptionHistoryResponse> mine(String userId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        return subscriptionRepository.findByProfileIdOrderByCreatedAtDesc(profile.getId()).stream()
                .map(subscription -> toResponse(subscription, null))
                .toList();
    }

    /** Every member's plans in the caller's organization, newest start first. */
    public Page<SubscriptionHistoryResponse> members(Pageable pageable) {
        List<SubscriptionHistoryResponse> rows = new ArrayList<>();
        for (DomainEnums.SubscriptionStatus status : DomainEnums.SubscriptionStatus.values()) {
            for (Subscription subscription : subscriptionRepository.findByStatus(status)) {
                if (organizationVisibility.callerCanSeeProfileId(subscription.getProfileId())) {
                    rows.add(toResponse(subscription, profileRepository.findById(subscription.getProfileId()).orElse(null)));
                }
            }
        }
        return InMemoryPaginator.paginate(rows, pageable,
                Comparator.comparing(SubscriptionHistoryResponse::getStartedAt, Comparator.nullsLast(Comparator.reverseOrder())));
    }

    private SubscriptionHistoryResponse toResponse(Subscription subscription, Profile memberProfile) {
        Instant now = clock.instant();
        boolean running = subscription.getStatus() == DomainEnums.SubscriptionStatus.ACTIVE && subscription.getExpiresAt().isAfter(now);
        DomainEnums.SubscriptionStatus status = subscription.getStatus() == DomainEnums.SubscriptionStatus.ACTIVE && !running
                ? DomainEnums.SubscriptionStatus.EXPIRED : subscription.getStatus();
        // Usage stops where the plan stopped: its end, or the moment it was cancelled.
        Instant end = running ? now : (status == DomainEnums.SubscriptionStatus.CANCELLED && subscription.getUpdatedAt() != null
                ? earlier(subscription.getUpdatedAt(), subscription.getExpiresAt()) : subscription.getExpiresAt());
        Optional<SubscriptionPlan> plan = subscriptionPlanRepository.findById(subscription.getPlanId());
        Optional<PaymentTransaction> payment = subscription.getPaymentTransactionId() == null
                ? Optional.empty() : paymentTransactionRepository.findById(subscription.getPaymentTransactionId());
        String profileId = subscription.getProfileId();
        return SubscriptionHistoryResponse.builder()
                .id(subscription.getId())
                .planId(subscription.getPlanId())
                .planName(plan.map(SubscriptionPlan::getName).orElse(null))
                .tier(plan.map(SubscriptionPlan::getTier).map(Enum::name).orElse(null))
                .startedAt(subscription.getStartedAt())
                .expiresAt(subscription.getExpiresAt())
                .status(status)
                .current(running)
                .amount(payment.map(p -> Money.ofNullable(p.getAmount(), p.getCurrency())).orElse(null))
                .paymentTransactionId(subscription.getPaymentTransactionId())
                .contactViewsUsed(between(contactRevealRepository.countByViewerProfileIdAndRevealedAtAfter(profileId, before(subscription.getStartedAt())),
                        contactRevealRepository.countByViewerProfileIdAndRevealedAtAfter(profileId, end)))
                .contactViewsIncluded(plan.map(SubscriptionPlan::getContactViews).orElse(0))
                .interestsSent(between(interestRepository.countBySenderProfileIdAndCreatedAtAfter(profileId, before(subscription.getStartedAt())),
                        interestRepository.countBySenderProfileIdAndCreatedAtAfter(profileId, end)))
                .messagesSent(messageRepository.countSentByProfileBetween(profileId, subscription.getStartedAt(), end))
                .profileViewsReceived(profileViewRepository.countViewsOfProfileBetween(profileId, subscription.getStartedAt(), end))
                .profilesSaved(favoriteRepository.countSavedByProfileBetween(profileId, subscription.getStartedAt(), end))
                .premiumSearches(searchActivityRepository.countByProfileBetween(profileId, subscription.getStartedAt(), end))
                .profileId(memberProfile == null ? null : profileId)
                .memberName(memberProfile == null ? null : memberProfile.getFullName())
                .memberEmail(memberProfile == null ? null : userRepository.findById(memberProfile.getUserId()).map(u -> u.getEmail()).orElse(null))
                .build();
    }

    /** Rows after {@code start} minus rows after {@code end}: those in between. */
    private static long between(long afterStart, long afterEnd) {
        return Math.max(0, afterStart - afterEnd);
    }

    /** Counting is "after", so the start itself is included by counting from just before it. */
    private static Instant before(Instant start) {
        return start.minusMillis(1);
    }

    private static Instant earlier(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
