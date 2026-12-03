package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.PurchaseCheckoutResponse;
import com.matrimonial.api.dto.SubscriptionResponse;
import com.matrimonial.api.exception.InvalidCredentialsException;
import com.matrimonial.api.exception.PaymentNotSucceededException;
import com.matrimonial.api.exception.PaymentTransactionAccessDeniedException;
import com.matrimonial.api.exception.SubscriptionNotFoundException;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.sales.MatrimonySalesJournalService;
import com.matrimonial.api.service.payment.gateway.PaymentCustomerInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * A renewal (or a repurchase after cancellation/expiry) creates a new Subscription row
 * rather than extending an old one - see Subscription's Javadoc. "Currently active" is
 * always recomputed from status==ACTIVE && expiresAt in the future at read time, never a
 * scheduled job flipping stale rows to EXPIRED - see DomainEnums.SubscriptionStatus.
 */
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private final ProfileService profileService;
    private final UserRepository userRepository;
    private final SubscriptionPlanService subscriptionPlanService;
    private final SubscriptionRepository subscriptionRepository;
    private final PaymentTransactionService paymentTransactionService;
    private final MatrimonySalesJournalService salesJournal;

    public PurchaseCheckoutResponse purchase(String userId, String planId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        SubscriptionPlan plan = subscriptionPlanService.findActiveOrThrow(planId);
        PaymentCustomerInfo customer = customerInfoFor(userId, profile);

        PaymentInitiationResult initiation = paymentTransactionService.initiate(profile.getId(),
                DomainEnums.PaymentTransactionType.SUBSCRIPTION, planId, plan.getPrice(), plan.getCurrency(), plan.getName(), customer);

        return PurchaseCheckoutResponse.builder()
                .transactionId(initiation.transaction().getId())
                .redirectUrl(initiation.redirectUrl())
                .formFields(initiation.formFields())
                .clientParams(initiation.clientParams())
                .gatewayType(initiation.transaction().getGatewayType())
                .completionMode(initiation.completionMode())
                .build();
    }

    /** Idempotent - confirming an already-fulfilled transaction just returns the existing Subscription rather than creating a second one. */
    public SubscriptionResponse confirmPurchase(String userId, String transactionId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        PaymentTransaction transaction = paymentTransactionService.refreshStatus(transactionId);
        if (!transaction.getProfileId().equals(profile.getId())) {
            throw new PaymentTransactionAccessDeniedException();
        }

        Optional<Subscription> alreadyFulfilled = subscriptionRepository.findByProfileIdOrderByCreatedAtDesc(profile.getId()).stream()
                .filter(sub -> sub.getPaymentTransactionId().equals(transactionId))
                .findFirst();
        if (alreadyFulfilled.isPresent()) {
            return toResponse(alreadyFulfilled.get());
        }

        if (transaction.getStatus() != DomainEnums.PaymentStatus.SUCCEEDED) {
            throw new PaymentNotSucceededException();
        }

        // The paid purchase is one SALE in the Wallet-only ledger, keyed by the payment (app.sales-journal, off by default; never
        // throws). Recorded before the subscription is stored, so a crash in between still books the money received and a repeat
        // confirmation records nothing twice.
        salesJournal.recordGatewaySale(transaction);

        SubscriptionPlan plan = subscriptionPlanService.findByIdOrThrow(transaction.getReferenceId());
        Instant now = Instant.now();
        Subscription subscription = subscriptionRepository.save(Subscription.builder()
                .profileId(profile.getId())
                .planId(plan.getId())
                .paymentTransactionId(transactionId)
                .startedAt(now)
                .expiresAt(now.plus(plan.getDurationDays(), ChronoUnit.DAYS))
                .status(DomainEnums.SubscriptionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());

        return toResponse(subscription);
    }

    /** The active plan Ops or an agent chose when activating a customer; unknown or inactive plans are refused. */
    public SubscriptionPlan activePlanOrThrow(String planId) {
        return subscriptionPlanService.findActiveOrThrow(planId);
    }

    /**
     * Starts the subscription an offline payment bought, for the plan's duration from now. Tied to the settled payment, so
     * repeating the call for the same payment returns the existing subscription instead of starting a second one.
     */
    public Subscription grantForOfflinePayment(String profileId, SubscriptionPlan plan, String paymentTransactionId) {
        Optional<Subscription> existing = subscriptionRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .filter(sub -> paymentTransactionId.equals(sub.getPaymentTransactionId()))
                .findFirst();
        if (existing.isPresent()) {
            return existing.get();
        }
        Instant now = Instant.now();
        return subscriptionRepository.save(Subscription.builder()
                .profileId(profileId)
                .planId(plan.getId())
                .paymentTransactionId(paymentTransactionId)
                .startedAt(now)
                .expiresAt(now.plus(plan.getDurationDays(), ChronoUnit.DAYS))
                .status(DomainEnums.SubscriptionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());
    }

    public Optional<SubscriptionResponse> getMyCurrentSubscription(String userId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        return currentActive(profile.getId()).map(this::toResponse);
    }

    public SubscriptionResponse cancel(String userId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        Subscription subscription = currentActive(profile.getId()).orElseThrow(SubscriptionNotFoundException::new);
        subscription.setStatus(DomainEnums.SubscriptionStatus.CANCELLED);
        subscription.setUpdatedAt(Instant.now());
        return toResponse(subscriptionRepository.save(subscription));
    }

    /**
     * Ends the subscription a refunded purchase paid for, and says in words what happened.
     * Targets the subscription created by that specific transaction rather than "the current
     * one" - refunding an old payment must not cancel a newer subscription the customer has
     * since bought and is still using.
     */
    String revokeForTransaction(String transactionId, String profileId) {
        Optional<Subscription> purchased = subscriptionRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .filter(sub -> transactionId.equals(sub.getPaymentTransactionId()))
                .findFirst();
        if (purchased.isEmpty()) {
            return "No subscription had been activated for this payment, so nothing was cancelled.";
        }

        Subscription subscription = purchased.get();
        // "the Premium Monthly subscription" when the plan still exists, plain "the
        // subscription" when it has since been deleted.
        String subject = planNameOf(subscription)
                .map(name -> "the " + name + " subscription")
                .orElse("the subscription");

        if (subscription.getStatus() == DomainEnums.SubscriptionStatus.CANCELLED) {
            return "%s bought with this payment was already cancelled.".formatted(capitalize(subject));
        }

        subscription.setStatus(DomainEnums.SubscriptionStatus.CANCELLED);
        subscription.setUpdatedAt(Instant.now());
        subscriptionRepository.save(subscription);
        return "Cancelled %s bought with this payment.".formatted(subject);
    }

    /** Empty when the plan has since been deleted - a missing name must not break the message. */
    private Optional<String> planNameOf(Subscription subscription) {
        try {
            return Optional.of(subscriptionPlanService.findByIdOrThrow(subscription.getPlanId()).getName());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static String capitalize(String text) {
        return text.substring(0, 1).toUpperCase() + text.substring(1);
    }

    /** The entitlement check other features gate on (see Phase 4) - true only while status==ACTIVE and expiresAt is still in the future. */
    public boolean isActive(String profileId) {
        return currentActive(profileId).isPresent();
    }

    /** A running subscription together with the plan it is on. */
    public record ActiveMembership(Subscription subscription, SubscriptionPlan plan) {
    }

    /** The member's running subscription and its plan; empty for a free member or when the plan can no longer be read. */
    public Optional<ActiveMembership> activeMembership(String profileId) {
        return currentActive(profileId).flatMap(subscription -> {
            try {
                return Optional.of(new ActiveMembership(subscription, subscriptionPlanService.findByIdOrThrow(subscription.getPlanId())));
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        });
    }

    /** True while the member's plan lifts the daily interest limit. */
    public boolean hasUnlimitedInterests(String profileId) {
        return activeMembership(profileId).map(m -> m.plan().isUnlimitedInterests()).orElse(false);
    }

    /** True while the member's plan opens the advanced search filters. */
    public boolean hasPremiumSearchFilters(String profileId) {
        return activeMembership(profileId).map(m -> m.plan().isPremiumSearchFilters()).orElse(false);
    }

    /** Of the given profiles, those whose running plan lists them ahead in search. */
    public java.util.Set<String> highlightedProfileIds(java.util.Collection<String> profileIds) {
        return profileIds.stream()
                .filter(id -> activeMembership(id).map(m -> m.plan().isProfileHighlight()).orElse(false))
                .collect(java.util.stream.Collectors.toSet());
    }

    private Optional<Subscription> currentActive(String profileId) {
        Instant now = Instant.now();
        List<Subscription> subscriptions = subscriptionRepository.findByProfileIdOrderByCreatedAtDesc(profileId);
        return subscriptions.stream()
                .filter(sub -> sub.getStatus() == DomainEnums.SubscriptionStatus.ACTIVE && sub.getExpiresAt().isAfter(now))
                .findFirst();
    }

    private PaymentCustomerInfo customerInfoFor(String userId, Profile profile) {
        User user = userRepository.findById(userId).orElseThrow(InvalidCredentialsException::new);
        return new PaymentCustomerInfo(user.getId(), profile.getFullName(), user.getEmail(), user.getPhoneNumber());
    }

    private SubscriptionResponse toResponse(Subscription subscription) {
        SubscriptionPlan plan = subscriptionPlanService.findByIdOrThrow(subscription.getPlanId());
        return SubscriptionResponse.builder()
                .id(subscription.getId())
                .planId(plan.getId())
                .planName(plan.getName())
                .startedAt(subscription.getStartedAt())
                .expiresAt(subscription.getExpiresAt())
                .status(subscription.getStatus())
                .build();
    }
}
