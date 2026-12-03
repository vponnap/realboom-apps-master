package com.matrimonial.api.service.sales;

import com.matrimonial.api.config.MatrimonySalesJournalProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.franchise.FranchiseLedgerClient;
import com.matrimonial.api.util.Money;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * The agent's activation commission as a franchise commission plan event (owner decision 2026-11-09: the franchise service's plans
 * are the only commission source, the Wallet no longer pays agent commission). When Ops activates a customer an agent added, one
 * {@code MATRIMONY_ACTIVATION} event goes to Rider_FranchiseService's internal ledger posting
 * ({@link FranchiseLedgerClient}), naming the agent so the plan's AGENT line can pay them.
 *
 * <ul>
 *   <li>Event id {@code MATRIMONY:ACTIVATION:<customerUserId>}: one per customer, so a repeat (a retry, an Ops replay) books nothing
 *       twice. The organization is the customer's, from their stored account, never from a request.</li>
 *   <li>Only for a customer served by a franchise: a DIRECT organization (or a customer in no franchise) has no agent share
 *       (docs/OPERATING_MODEL_DESIGN.md, section 6), so nothing is posted for it.</li>
 *   <li>The gross is the onboarding fee the customer paid (the franchise engine shares an amount above zero only); with no paid fee
 *       there is nothing to share and nothing is posted.</li>
 *   <li>It is posted with no payment, so the franchise service only books its ledger and never a second Wallet SALE for the fee
 *       (the fee itself is already a sale), and under a vertical of its own ({@code app.sales-journal.activation-vertical}, by default
 *       the application code plus {@code _ACTIVATION}) so the plan for it can share the fee with the agent alone. Until the
 *       organization has a commission plan for that vertical the franchise service answers 404 and this call fails: the referral
 *       then stays unrewarded and Ops can replay it.</li>
 *   <li>Behind {@code app.sales-journal.enabled} and {@code app.sales-journal.activation-commission-enabled} (off by default).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MatrimonyActivationCommissionService {

    /** What happened to an activation commission request. */
    public enum Outcome {
        /** Switched off: nothing was sent and nothing is owed yet (the referral stays open for a later replay). */
        OFF,
        /** Not applicable for this customer (no franchise, no paid fee, unknown customer): nothing is owed, ever. */
        NOT_APPLICABLE,
        /** The franchise ledger stored the event. */
        POSTED,
        /** The franchise ledger already had the event: nothing booked twice. */
        ALREADY_POSTED
    }

    private final MatrimonySalesJournalProperties properties;
    private final MatrimonySaleOperatorResolver operators;
    private final FranchiseLedgerClient ledger;
    private final UamAuthProperties uamAuth;
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final PaymentTransactionRepository payments;
    private final Clock clock;

    /** Whether activation commissions are sent to the franchise service. */
    public boolean isEnabled() {
        return properties.isEnabled() && properties.isActivationCommissionEnabled();
    }

    /**
     * Posts the activation event of an agent-added customer.
     *
     * @param agentUserId    the agent who added the customer
     * @param customerUserId the activated customer
     * @throws RuntimeException when the franchise service or UAM cannot answer or refuses (for example no commission plan for the
     *                          activation vertical yet): the caller leaves the referral unrewarded so it can be replayed
     */
    public Outcome post(String agentUserId, String customerUserId) {
        if (!isEnabled()) {
            return Outcome.OFF;
        }
        if (isBlank(agentUserId) || isBlank(customerUserId)) {
            return Outcome.NOT_APPLICABLE;
        }
        String eventId = MatrimonySaleKeys.activationEventId(customerUserId);
        Optional<User> customer = users.findById(customerUserId);
        if (customer.isEmpty() || isBlank(customer.get().getTenantId())) {
            log.warn("matrimony.activation.skipped eventId={}: the customer has no organization, so no commission can be booked", eventId);
            return Outcome.NOT_APPLICABLE;
        }
        MatrimonySaleOperatorResolver.Operator operator = operators.resolve(customer.get().getTenantId(), customer.get().getFranchiseId());
        if (operator.type() != OperatorType.FRANCHISE) {
            log.info("matrimony.activation.skipped eventId={}: the customer's sales are run by the organization, which has no agent share", eventId);
            return Outcome.NOT_APPLICABLE;
        }
        Optional<PaymentTransaction> fee = paidOnboardingFee(customerUserId);
        if (fee.isEmpty()) {
            log.info("matrimony.activation.skipped eventId={}: no paid onboarding fee to share", eventId);
            return Outcome.NOT_APPLICABLE;
        }
        FranchiseLedgerClient.PostingResult result = ledger.post(new FranchiseLedgerClient.Posting(
                customer.get().getTenantId(), operator.franchiseId(), eventId, MatrimonySalesConstants.ACTIVATION_EVENT_TYPE,
                vertical(), Money.of(fee.get().getAmount(), fee.get().getCurrency()),
                LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC), agentUserId, null));
        log.info("matrimony.activation.posted eventId={} tenantId={} duplicate={}", eventId, customer.get().getTenantId(), result.duplicate());
        return result.duplicate() ? Outcome.ALREADY_POSTED : Outcome.POSTED;
    }

    /** The vertical (commission plan key) the event is posted under. */
    String vertical() {
        String configured = properties.getActivationVertical();
        return isBlank(configured)
                ? uamAuth.primaryApplicationCode() + MatrimonySalesConstants.ACTIVATION_VERTICAL_SUFFIX
                : configured.trim();
    }

    private Optional<PaymentTransaction> paidOnboardingFee(String customerUserId) {
        return profiles.findByUserId(customerUserId).map(Profile::getId)
                .flatMap(profileId -> payments.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                        .filter(t -> t.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE
                                && t.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED
                                && t.getAmount() != null && t.getAmount().signum() > 0)
                        .findFirst());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
