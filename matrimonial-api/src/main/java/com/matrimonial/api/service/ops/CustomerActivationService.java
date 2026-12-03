package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.ActivateCustomerRequest;
import com.matrimonial.api.dto.CreditBalanceResponse;
import com.matrimonial.api.dto.CustomerActivationResponse;
import com.matrimonial.api.dto.GrantCreditsRequest;
import com.matrimonial.api.exception.CreditPacksDiscontinuedException;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.referral.ReferralRewardService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.notification.AccountActivationNotifier;
import com.matrimonial.api.service.payment.OfflinePaymentService;
import com.matrimonial.api.dto.PendingCustomerResponse;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Offline-payment activation: the customer pays outside the app, Ops confirms it and flips
 * the account from PENDING_ACTIVATION to ACTIVE. There is no gateway record to audit, so every
 * action here is written to the audit log with the Ops user's payment reference.
 *
 * Matrimony no longer grants credits itself: Rider_WalletService is the only source of credits, so an
 * activation that asks for credits, and the manual grant endpoint, answer 410 CREDIT_PACKS_DISCONTINUED
 * (ops grant credits from the wallet admin screens instead).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerActivationService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final AuditLogService auditLogService;
    private final ReferralRewardService referralRewardService;
    private final OfflinePaymentService offlinePaymentService;
    private final OperationalSettingsService operationalSettingsService;
    private final AccountActivationNotifier activationNotifier;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final com.matrimonial.api.service.payment.SubscriptionService subscriptionService;
    private final com.matrimonial.api.service.sales.MatrimonySalesJournalService salesJournal;
    private final com.matrimonial.api.service.agent.CustomerConsentService consentService;

    public CustomerActivationResponse activate(String actorUserId, String customerUserId, ActivateCustomerRequest request) {
        // Refused before anything is changed, so ops can simply retry without the credit fields.
        if (request.getCreditType() != null || request.getCreditAmount() != null) {
            throw new CreditPacksDiscontinuedException();
        }

        User customer = findCustomerOrThrow(customerUserId);
        // The plan is looked up first so an unknown plan is refused before the account changes. Its price is the amount settled.
        com.matrimonial.api.domain.SubscriptionPlan plan = request.getPlanId() == null || request.getPlanId().isBlank()
                ? null : subscriptionService.activePlanOrThrow(request.getPlanId().trim());
        // Only a pending account is activated - SUSPENDED/DEACTIVATED/DELETED carry their own meaning
        // and must not be silently overridden by a payment confirmation. An already ACTIVE account
        // is left as is so a repeated click (or a top-up through this endpoint) is harmless.
        if (customer.getAccountStatus() != DomainEnums.AccountStatus.PENDING_ACTIVATION
                && customer.getAccountStatus() != DomainEnums.AccountStatus.ACTIVE) {
            throw new InvalidCustomerActivationException(
                    "Only a pending account can be activated (current status: " + customer.getAccountStatus() + ")");
        }

        boolean wasPending = customer.getAccountStatus() == DomainEnums.AccountStatus.PENDING_ACTIVATION;
        // A customer an agent created is only published once they (not the agent) have consented.
        if (wasPending && consentService.blocksActivation(customer)) {
            throw new com.matrimonial.api.exception.CustomerConsentRequiredException();
        }
        if (wasPending) {
            customer.setAccountStatus(DomainEnums.AccountStatus.ACTIVE);
            customer.setUpdatedAt(Instant.now());
            customer = userRepository.save(customer);
        }

        // Record the money as offline-settled: turns an agent's "collected" record into a settled one, or
        // records a direct payment to the team. A customer with no profile yet has nothing to attach it to.
        String settledNote = "";
        com.matrimonial.api.domain.Subscription granted = null;
        if (wasPending) {
            var settled = offlinePaymentService.settle(profileIdOf(customerUserId),
                    plan != null ? plan.getPrice() : Money.valueOf(request.getAmountReceived()), operationalSettingsService.onboardingFeeAmount(),
                    plan != null ? plan.getCurrency() : operationalSettingsService.onboardingFeeCurrency(), request.getPaymentReference());
            if (settled.isPresent()) {
                // A fee paid straight to the organization or team is booked here as an OFFLINE sale, the Ops user as its collector
                // (same per-profile key as an agent's collection, so never twice); an agent's collection was booked when collected.
                salesJournal.recordOpsConfirmedSale(actorUserId, settled.get());
                settledNote = " Offline payment settled: %s %s.".formatted(settled.get().getCurrency(), settled.get().getAmount().toPlainString());
                if (plan != null) {
                    granted = subscriptionService.grantForOfflinePayment(settled.get().getProfileId(), plan, settled.get().getId());
                    settledNote += " Plan %s until %s.".formatted(plan.getName(), granted.getExpiresAt());
                }
            }
        }

        // Tell the customer how to sign in. Never undoes the activation: the notification is best effort.
        if (wasPending) {
            notifyActivated(customer, customerUserId);
        }

        // Pay the referring agent (if any) now that the customer has genuinely paid - a no-op on
        // a repeat activation, since a referral is only ever rewarded once.
        int agentCredits = wasPending ? referralRewardService.rewardFor(actorUserId, customerUserId) : 0;

        auditLogService.record(actorUserId, DomainEnums.AuditAction.CUSTOMER_ACTIVATED,
                DomainEnums.AuditEntityType.USER, customerUserId,
                "%s -> ACTIVE. Payment reference: %s.%s".formatted(
                        wasPending ? "PENDING_ACTIVATION" : "ACTIVE (no change)", request.getPaymentReference(), "")
                        + settledNote
                        + (agentCredits > 0 ? " Agent earned %d referral credits.".formatted(agentCredits) : ""));
        log.info("Customer {} activated by ops user {}", customerUserId, actorUserId);

        return CustomerActivationResponse.builder()
                .userId(customer.getId())
                .accountStatus(customer.getAccountStatus())
                .creditBalance(null)
                .planName(granted == null || plan == null ? null : plan.getName())
                .planExpiresAt(granted == null ? null : granted.getExpiresAt())
                .build();
    }

    /** Oldest registration first, so the customer who has been waiting longest is at the top of the queue. */
    public Page<PendingCustomerResponse> listPending(Pageable pageable) {
        return listPending(pageable, null);
    }

    /** @param source when given, only customers who came to exist that way (SELF, AGENT, OPS); null lists them all */
    public Page<PendingCustomerResponse> listPending(Pageable pageable, DomainEnums.RegistrationSource source) {
        List<PendingCustomerResponse> pending = userRepository.findByAccountStatus(DomainEnums.AccountStatus.PENDING_ACTIVATION).stream()
                .filter(user -> user.getRoles().contains(DomainEnums.Role.CUSTOMER))
                .filter(user -> source == null || sourceOf(user) == source)
                .filter(user -> organizationVisibility.callerCanSeeUser(user.getId()))
                .map(user -> {
                    Optional<Profile> profile = profileRepository.findByUserId(user.getId());
                    var collected = profile.flatMap(p -> offlinePaymentService.findCollected(p.getId()));
                    return PendingCustomerResponse.builder()
                            .onboardingFeeAmount(Money.ofNullable(operationalSettingsService.onboardingFeeAmount(),
                                    operationalSettingsService.onboardingFeeCurrency()))
                            .collectedAmount(collected.map(t -> Money.ofNullable(t.getAmount(), t.getCurrency())).orElse(null))
                            .collectedDetails(collected.map(t -> t.getGatewayReference()).orElse(null))
                            .userId(user.getId())
                            .email(user.getEmail())
                            .phoneNumber(user.getPhoneNumber())
                            .registeredAt(user.getCreatedAt())
                            .registrationSource(sourceOf(user))
                            .profileId(profile.map(Profile::getId).orElse(null))
                            .fullName(profile.map(Profile::getFullName).orElse(null))
                            .build();
                })
                .toList();
        return InMemoryPaginator.paginate(pending, pageable, Comparator.comparing(PendingCustomerResponse::getRegisteredAt,
                Comparator.nullsLast(Comparator.naturalOrder())));
    }

    /** Retired: credits are granted from the RealBoom wallet (Rider_WalletService admin grants), never here. */
    public CreditBalanceResponse grantCredits(String actorUserId, String customerUserId, GrantCreditsRequest request) {
        throw new CreditPacksDiscontinuedException();
    }

    private void notifyActivated(User customer, String customerUserId) {
        try {
            String name = profileRepository.findByUserId(customerUserId).map(Profile::getFullName).orElse(null);
            activationNotifier.notifyActivated(customerUserId, name, customer.getEmail(), customer.getPhoneNumber());
        } catch (RuntimeException e) {
            log.warn("Could not send the activation email to customer {}: {}", customerUserId, e.getClass().getSimpleName());
        }
    }

    private String profileIdOf(String userId) {
        return profileRepository.findByUserId(userId).map(Profile::getId).orElse(null);
    }

    private User findCustomerOrThrow(String userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getRoles().contains(DomainEnums.Role.CUSTOMER))
                .filter(user -> organizationVisibility.callerCanSeeUser(user.getId()))
                .orElseThrow(CustomerNotFoundException::new);
    }

    /** A record written before the source was tracked counts as a self sign-up. */
    private static DomainEnums.RegistrationSource sourceOf(User user) {
        return user.getRegistrationSource() == null ? DomainEnums.RegistrationSource.SELF : user.getRegistrationSource();
    }
}
