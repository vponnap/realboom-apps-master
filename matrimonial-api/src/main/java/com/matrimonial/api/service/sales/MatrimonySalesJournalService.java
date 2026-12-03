package com.matrimonial.api.service.sales;

import com.matrimonial.api.config.MatrimonySalesJournalProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PaymentSource;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PostingStatus;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.SaleKind;
import com.matrimonial.api.repository.MatrimonySaleRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.franchise.FranchiseLedgerClient;
import com.matrimonial.api.util.Money;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Posts matrimony sales to the Wallet-only ledger as one SALE journal each (docs/OPERATING_MODEL_DESIGN.md, section 6), the way
 * rides are: the sale goes to Rider_FranchiseService's internal ledger posting with how it was paid, and the franchise service books
 * the one Wallet journal with every party's share (Wallet is the only writer of money; this service keeps no balance).
 * <ul>
 *   <li>A confirmed gateway purchase (subscription or credit pack) is one GATEWAY sale keyed by its payment
 *       ({@code MATRIMONY:SALE:<paymentTransactionId>}).</li>
 *   <li>A new offline onboarding-fee collection is one OFFLINE sale ({@code MATRIMONY:OFFLINE_SALE:<profileId>}) in place of the old
 *       {@code OFFLINE_COLLECTION} journal; the staff member who collected the cash is named only as its collector.</li>
 * </ul>
 * Each sale is first stored as a {@link MatrimonySale} row (the local outbox, unique on its event id) and then posted by
 * {@link MatrimonySalesJournalJob}, with backoff, until the franchise service has it; every call carries the event id, so a repeat
 * books nothing twice. The organization is the customer's, stored from their token, never taken from a request body. Behind
 * {@code app.sales-journal.enabled} (off by default): while off nothing here records or posts anything.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MatrimonySalesJournalService {

    private final MatrimonySaleRepository sales;
    private final MatrimonySalesJournalProperties properties;
    private final MatrimonySaleOperatorResolver operators;
    private final FranchiseLedgerClient ledger;
    private final UamAuthProperties uamAuth;
    private final ProfileRepository profiles;
    private final UserRepository users;
    private final ReferralRepository referrals;
    private final PaymentTransactionRepository payments;
    private final Clock clock;

    /** Whether new sales are recorded and posted. */
    public boolean isEnabled() {
        return properties.isEnabled();
    }

    /**
     * Records a confirmed gateway purchase as a sale to post. Nothing when the switch is off, the payment has not succeeded, it was
     * not paid through a gateway, or it is not a subscription or credit pack. Never throws: the purchase is never undone by the
     * ledger; a sale that could not be recorded is logged with its key.
     */
    public void recordGatewaySale(PaymentTransaction transaction) {
        if (!properties.isEnabled() || transaction == null || transaction.getId() == null
                || transaction.getStatus() != DomainEnums.PaymentStatus.SUCCEEDED
                || transaction.getGatewayType() == null || transaction.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE) {
            return;
        }
        SaleKind kind = gatewayKindOf(transaction.getType());
        if (kind == null) {
            return;
        }
        String eventId = MatrimonySaleKeys.gatewaySaleEventId(transaction.getId());
        try {
            if (sales.findByEventId(eventId).isPresent()) {
                return;
            }
            Optional<User> customer = customerOf(transaction.getProfileId());
            if (customer.isEmpty() || isBlank(customer.get().getTenantId())) {
                log.warn("matrimony.sale.skipped eventId={}: the customer has no organization, so the sale cannot be booked", eventId);
                return;
            }
            record(MatrimonySale.builder()
                    .eventId(eventId)
                    .kind(kind)
                    .source(PaymentSource.GATEWAY)
                    .referenceId(transaction.getId())
                    .profileId(transaction.getProfileId())
                    .amount(transaction.getAmount())
                    .currency(transaction.getCurrency()), customer.get());
        } catch (DataIntegrityViolationException duplicate) {
            log.info("matrimony.sale.already-recorded eventId={}", eventId);
        } catch (RuntimeException e) {
            log.error("MATRIMONY SALE NOT RECORDED: gateway sale {} of payment {} must be recorded again: {}", eventId,
                    transaction.getId(), e.toString());
        }
    }

    /**
     * Records a new offline onboarding-fee collection as an OFFLINE sale, in place of the old {@code OFFLINE_COLLECTION} journal.
     *
     * @return true when the collection belongs to the sale (recorded now or before): the caller must then not post the old
     *         journal. False when the switch is off, the customer has no organization, or the profile already had an agent
     *         collection before this one (that one was keyed {@code MATRIMONY:OFFLINE_COLLECTION:<profileId>}, so the old path
     *         answers a repeat with it and posts nothing new): the caller then keeps the old path. A profile therefore never has
     *         both journals.
     */
    public boolean recordOfflineSale(String collectorUserId, String profileId, Money amount) {
        if (!properties.isEnabled() || isBlank(profileId) || amount == null) {
            return false;
        }
        String eventId = MatrimonySaleKeys.offlineSaleEventId(profileId);
        try {
            if (sales.findByEventId(eventId).isPresent()) {
                return true;
            }
            Optional<User> customer = customerOf(profileId);
            if (customer.isEmpty() || isBlank(customer.get().getTenantId())) {
                log.warn("matrimony.sale.legacy eventId={}: the customer has no organization; the collection keeps the old journal", eventId);
                return false;
            }
            if (earlierAgentCollections(profileId)) {
                log.info("matrimony.sale.legacy eventId={}: the profile's first collection was posted the old way; kept on that key", eventId);
                return false;
            }
            record(MatrimonySale.builder()
                    .eventId(eventId)
                    .kind(SaleKind.ONBOARDING_FEE)
                    .source(PaymentSource.OFFLINE)
                    .referenceId(profileId)
                    .profileId(profileId)
                    .collectorUserId(collectorUserId)
                    .amount(amount.value())
                    .currency(amount.code()), customer.get());
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            // recorded meanwhile by another call: still the sale's
            return true;
        } catch (RuntimeException e) {
            // Never fall back to the old journal here: the row may exist, and one collection must never get both.
            log.error("MATRIMONY SALE NOT RECORDED: offline sale {} collected by {} ({}) must be recorded again: {}", eventId,
                    collectorUserId, amount, e.toString());
            return true;
        }
    }

    /**
     * Records an onboarding fee the customer paid straight to the organization or team (bank transfer, UPI ...) and Ops confirmed on
     * activation, as an OFFLINE sale under the same per-profile key as an agent's collection ({@code MATRIMONY:OFFLINE_SALE:<profileId>}),
     * so a fee is never booked twice whoever collected it. The confirming Ops user is named as the collector (who answers for the money
     * in the offline sales account), never as a payee; the operator is resolved as for every sale (DIRECT: the organization only).
     * Nothing when the switch is off, or for a fee an agent collected (that one was booked when the agent recorded it, as a sale or
     * as the old {@code OFFLINE_COLLECTION} journal, so it must not be booked again here). Never throws.
     *
     * @param settled the onboarding payment Ops settled on activation
     * @return true when the fee belongs to a sale (recorded now or before)
     */
    public boolean recordOpsConfirmedSale(String opsUserId, PaymentTransaction settled) {
        if (!properties.isEnabled() || settled == null || isBlank(opsUserId)
                || settled.getGatewayType() != DomainEnums.PaymentGatewayType.OFFLINE
                || settled.getType() != DomainEnums.PaymentTransactionType.ONBOARDING_FEE
                || settled.getStatus() != DomainEnums.PaymentStatus.SUCCEEDED
                || settled.getAmount() == null || settled.getAmount().signum() <= 0) {
            return false;
        }
        if (settled.getGatewayReference() != null && settled.getGatewayReference().contains(MatrimonySalesConstants.AGENT_COLLECTION_MARKER)) {
            return false;
        }
        return recordOfflineSale(opsUserId, settled.getProfileId(), Money.of(settled.getAmount(), settled.getCurrency()));
    }

    /** Whether the profile's offline fee belongs to an OFFLINE sale (so the old {@code OFFLINE_COLLECTION} must never be posted for it). */
    public boolean hasOfflineSale(String profileId) {
        return !isBlank(profileId) && sales.findByEventId(MatrimonySaleKeys.offlineSaleEventId(profileId)).isPresent();
    }

    /**
     * One run of the background posting: up to {@code batchSize} due sales, oldest first, each with its own organization. One sale's
     * failure never stops the run.
     *
     * @return how many sales were booked
     */
    public int postDue() {
        if (!properties.isEnabled()) {
            return 0;
        }
        int booked = 0;
        for (MatrimonySale sale : sales.findDue(clock.instant(), Math.max(1, properties.getBatchSize()))) {
            try {
                if (post(sale)) {
                    booked++;
                }
            } catch (RuntimeException e) {
                // for example changed by another instance meanwhile: picked up again next run
                log.warn("matrimony.sale.post.skipped eventId={} reason={}", sale.getEventId(), e.getClass().getSimpleName());
            }
        }
        return booked;
    }

    /**
     * Posts one sale and stores the outcome; a failure backs off. Before the first call the sale is marked as sent (optimistic lock):
     * from then on a refund never changes the row, so the amount the ledger stores is always the one the row says. The sale is
     * POSTED only when the franchise service answers {@code SALE_BOOKED} (the Wallet journal exists); any other answer, such as
     * {@code SALES_JOURNAL_DISABLED}, arrives as {@link com.matrimonial.api.service.franchise.SaleNotBookedException} and the sale
     * stays PENDING with backoff.
     */
    boolean post(MatrimonySale sale) {
        Instant now = clock.instant();
        try {
            if (sale.getOperatorType() == null) {
                resolveOperator(sale);
            }
            if (sale.getFirstSentAt() == null) {
                sale.setFirstSentAt(now);
                sale.setUpdatedAt(now);
                // a refund that changed the row meanwhile wins: this save fails and the sale is picked up again next run
                sale = sales.save(sale);
            }
            ledger.post(postingOf(sale));
            sale.setStatus(PostingStatus.POSTED);
            sale.setPostedAt(now);
            sale.setNextAttemptAt(null);
            sale.setLastError(null);
            sale.setUpdatedAt(now);
            sales.save(sale);
            log.info("matrimony.sale.posted eventId={} tenantId={} operator={}", sale.getEventId(), sale.getTenantId(), sale.getOperatorType());
            return true;
        } catch (RuntimeException e) {
            int failures = sale.getAttempts();
            sale.setAttempts(failures + 1);
            sale.setNextAttemptAt(now.plus(MatrimonySaleKeys.backoff(failures, properties.getRetryBase(), properties.getRetryMax())));
            sale.setLastError(MatrimonySaleKeys.truncate(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
            sale.setUpdatedAt(now);
            sales.save(sale);
            log.warn("matrimony.sale.pending eventId={} attempts={} reason={}", sale.getEventId(), sale.getAttempts(), e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * The sale as the franchise ledger posting takes it, for what is left after refunds taken off before posting. It never names an
     * agent itself; the agent of record stays on the row, and the collector of an offline fee is named only as the payment's collector.
     * With {@code app.sales-journal.send-customer} it names the buyer, and the franchise service then books the plan's AGENT and
     * REFERRER shares to the customer's attributed agent and referrer (docs/FRANCHISE_PLAN.md, step 6, decision D6). Package-private
     * for tests.
     */
    FranchiseLedgerClient.Posting postingOf(MatrimonySale sale) {
        boolean franchise = sale.getOperatorType() == OperatorType.FRANCHISE;
        String collector = sale.getSource() == PaymentSource.OFFLINE ? sale.getCollectorUserId() : null;
        return new FranchiseLedgerClient.Posting(sale.getTenantId(), franchise ? sale.getFranchiseId() : null, sale.getEventId(),
                eventTypeOf(sale.getKind()), uamAuth.primaryApplicationCode(), Money.of(MatrimonySaleKeys.netAmount(sale), sale.getCurrency()),
                sale.getOccurredOn(), null, new FranchiseLedgerClient.Payment(sale.getSource().name(), collector),
                properties.isSendCustomer() ? sale.getCustomerUserId() : null);
    }

    private void record(MatrimonySale.MatrimonySaleBuilder builder, User customer) {
        Instant now = clock.instant();
        MatrimonySale sale = builder
                .tenantId(customer.getTenantId())
                .customerUserId(customer.getId())
                .occurredOn(LocalDate.ofInstant(now, ZoneOffset.UTC))
                .status(PostingStatus.PENDING)
                .attempts(0)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            // Fixed when the sale happens, as a ride's operator is at booking.
            applyOperator(sale, customer);
        } catch (RuntimeException e) {
            // UAM cannot answer now: stored unresolved, the posting job resolves it before booking (never a guessed operator).
            log.warn("matrimony.sale.operator.unresolved eventId={} reason={}", sale.getEventId(), e.getClass().getSimpleName());
        }
        sales.save(sale);
        log.info("matrimony.sale.recorded eventId={} tenantId={} kind={}", sale.getEventId(), sale.getTenantId(), sale.getKind());
    }

    private void resolveOperator(MatrimonySale sale) {
        User customer = users.findById(sale.getCustomerUserId())
                .orElseThrow(() -> new IllegalStateException("The sale's customer no longer exists: " + sale.getCustomerUserId()));
        applyOperator(sale, customer);
    }

    /**
     * The operator from the sale's own organization and its customer's franchise; for a franchise sale also its agent of record (the
     * collector of an offline fee, the agent who brought in the customer for a gateway purchase), kept on the row for reference only
     * and never sent as a payee (see {@link #postingOf}). An organization sale names no agent, whoever collected the cash.
     */
    private void applyOperator(MatrimonySale sale, User customer) {
        if (!Objects.equals(customer.getTenantId(), sale.getTenantId())) {
            throw new IllegalStateException("The customer belongs to another organization than the sale");
        }
        MatrimonySaleOperatorResolver.Operator operator = operators.resolve(sale.getTenantId(), customer.getFranchiseId());
        sale.setOperatorType(operator.type());
        sale.setFranchiseId(operator.franchiseId());
        sale.setAgentUserId(operator.type() == OperatorType.FRANCHISE ? agentOf(sale) : null);
    }

    private String agentOf(MatrimonySale sale) {
        if (sale.getSource() == PaymentSource.OFFLINE) {
            return sale.getCollectorUserId();
        }
        return referrals.findByReferredUserId(sale.getCustomerUserId()).stream()
                .map(Referral::getAgentUserId)
                .filter(agent -> !isBlank(agent))
                .findFirst()
                .orElse(null);
    }

    /** True when the profile has more than one agent collection: the earlier one was posted under the old per-profile key. */
    private boolean earlierAgentCollections(String profileId) {
        List<PaymentTransaction> collections = payments.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .filter(t -> t.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE
                        && t.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE
                        && t.getGatewayReference() != null
                        && t.getGatewayReference().contains(MatrimonySalesConstants.AGENT_COLLECTION_MARKER))
                .toList();
        return collections.size() > 1;
    }

    private Optional<User> customerOf(String profileId) {
        if (isBlank(profileId)) {
            return Optional.empty();
        }
        return profiles.findById(profileId).map(Profile::getUserId).flatMap(users::findById);
    }

    private static SaleKind gatewayKindOf(DomainEnums.PaymentTransactionType type) {
        if (type == DomainEnums.PaymentTransactionType.SUBSCRIPTION) {
            return SaleKind.SUBSCRIPTION;
        }
        if (type == DomainEnums.PaymentTransactionType.CREDIT_PACK) {
            return SaleKind.CREDIT_PACK;
        }
        return null;
    }

    private static String eventTypeOf(SaleKind kind) {
        return switch (kind) {
            case SUBSCRIPTION -> MatrimonySalesConstants.SUBSCRIPTION_EVENT_TYPE;
            case CREDIT_PACK -> MatrimonySalesConstants.CREDIT_PACK_EVENT_TYPE;
            case ONBOARDING_FEE -> MatrimonySalesConstants.ONBOARDING_FEE_EVENT_TYPE;
        };
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
