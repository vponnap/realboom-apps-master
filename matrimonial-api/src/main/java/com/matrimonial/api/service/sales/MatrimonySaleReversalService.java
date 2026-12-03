package com.matrimonial.api.service.sales;

import com.matrimonial.api.config.MatrimonySalesJournalProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PostingStatus;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.ReversalStatus;
import com.matrimonial.api.domain.sales.MatrimonySaleReversal;
import com.matrimonial.api.repository.MatrimonySaleRepository;
import com.matrimonial.api.repository.MatrimonySaleReversalRepository;
import com.matrimonial.api.service.franchise.FranchiseLedgerClient;
import com.matrimonial.api.util.Money;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Reverses a matrimony sale automatically when its purchase is refunded, fully or in part (docs/OPERATING_MODEL_DESIGN.md, section 6,
 * part 4b). The refunded part is given back through the same chain the sale took: Rider_FranchiseService shares it over the sale's
 * ledger entries in proportion (platform, owner, agent and tax alike) and books one Wallet SALE_REFUND journal.
 * <ul>
 *   <li>Each refund is one {@link MatrimonySaleReversal} row ({@code MATRIMONY:SALE_REVERSAL:<refundId>}, unique), the local outbox,
 *       applied at once and then by {@link MatrimonySalesJournalJob} with backoff until done; every call carries its event id, so a
 *       repeat gives nothing back twice.</li>
 *   <li>A sale never sent to the ledger is not posted and then reversed: the refund is taken off the pending row (cancelled when
 *       refunded in full). A sale already sent but not yet confirmed is left alone until it is POSTED, then reversed (the ledger may
 *       already hold it in full).</li>
 *   <li>A refund of a purchase made before the sales journal was on (no sale row) changes nothing.</li>
 *   <li>The organization is the stored sale's, never a value from the refund request.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MatrimonySaleReversalService {

    private final MatrimonySaleRepository sales;
    private final MatrimonySaleReversalRepository reversals;
    private final MatrimonySalesJournalProperties properties;
    private final FranchiseLedgerClient ledger;
    private final UamAuthProperties uamAuth;
    private final java.time.Clock clock;

    /**
     * Records the reversal of the sale a refund belongs to and tries to apply it at once. Nothing when the purchase has no sale (made
     * before the switch, or not a sale). Never throws: the refund itself is never undone by the ledger; a reversal that could not be
     * recorded is logged with its key.
     */
    public void recordRefund(Refund refund, PaymentTransaction transaction) {
        if (refund == null || refund.getId() == null || transaction == null || transaction.getId() == null
                || refund.getAmount() == null || refund.getAmount().signum() <= 0) {
            return;
        }
        String eventId = MatrimonySaleKeys.saleReversalEventId(refund.getId());
        try {
            Optional<MatrimonySale> sale = saleEventIdOf(transaction).flatMap(sales::findByEventId);
            if (sale.isEmpty()) {
                return;
            }
            if (reversals.findByEventId(eventId).isPresent()) {
                return;
            }
            MatrimonySale found = sale.get();
            if (found.getCurrency() != null && refund.getCurrency() != null && !found.getCurrency().equalsIgnoreCase(refund.getCurrency())) {
                log.error("MATRIMONY SALE NOT REVERSED: refund {} is in {} but sale {} is in {}", refund.getId(), refund.getCurrency(),
                        found.getEventId(), found.getCurrency());
                return;
            }
            BigDecimal amount = refund.getAmount().min(found.getAmount());
            Instant now = clock.instant();
            MatrimonySaleReversal stored = reversals.save(MatrimonySaleReversal.builder()
                    .tenantId(found.getTenantId())
                    .eventId(eventId)
                    .saleEventId(found.getEventId())
                    .refundId(refund.getId())
                    .paymentTransactionId(transaction.getId())
                    .amount(amount)
                    .currency(found.getCurrency())
                    .status(ReversalStatus.PENDING)
                    .attempts(0)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
            log.info("matrimony.sale.reversal.recorded eventId={} saleEventId={} tenantId={}", eventId, found.getEventId(), found.getTenantId());
            apply(stored);
        } catch (DataIntegrityViolationException duplicate) {
            log.info("matrimony.sale.reversal.already-recorded eventId={}", eventId);
        } catch (RuntimeException e) {
            log.error("MATRIMONY SALE REVERSAL NOT RECORDED: refund {} of payment {} must be reversed again ({}): {}", refund.getId(),
                    transaction.getId(), eventId, e.toString());
        }
    }

    /**
     * One run of the background reversals: up to {@code batchSize} due reversals, oldest first, each with its own organization. One
     * reversal's failure never stops the run. Runs only while the switch is on.
     *
     * @return how many reversals were applied
     */
    public int applyDue() {
        if (!properties.isEnabled()) {
            return 0;
        }
        int applied = 0;
        for (MatrimonySaleReversal reversal : reversals.findDue(clock.instant(), Math.max(1, properties.getBatchSize()))) {
            try {
                if (apply(reversal)) {
                    applied++;
                }
            } catch (RuntimeException e) {
                log.warn("matrimony.sale.reversal.skipped eventId={} reason={}", reversal.getEventId(), e.getClass().getSimpleName());
            }
        }
        return applied;
    }

    /** Applies one reversal by what its sale is now, and stores the outcome; a failure backs off. Package-private for tests. */
    boolean apply(MatrimonySaleReversal reversal) {
        Instant now = clock.instant();
        try {
            MatrimonySale sale = sales.findByEventId(reversal.getSaleEventId())
                    .orElseThrow(() -> new IllegalStateException("The reversed sale no longer exists: " + reversal.getSaleEventId()));
            if (!Objects.equals(sale.getTenantId(), reversal.getTenantId())) {
                throw new IllegalStateException("The sale belongs to another organization than its reversal");
            }
            if (sale.getStatus() == PostingStatus.CANCELLED) {
                return done(reversal, ReversalStatus.APPLIED_BEFORE_POSTING, now);
            }
            if (sale.getStatus() == PostingStatus.PENDING && sale.getFirstSentAt() == null) {
                // claimed first (optimistic lock), so two instances never both take the same refund off the sale
                reversal.setUpdatedAt(now);
                MatrimonySaleReversal claimed = reversals.save(reversal);
                takeOffPendingSale(sale, claimed, now);
                return done(claimed, ReversalStatus.APPLIED_BEFORE_POSTING, now);
            }
            if (sale.getStatus() != PostingStatus.POSTED) {
                // sent but not confirmed: the ledger may hold the whole sale, so wait for it to be POSTED and reverse it then
                reversal.setNextAttemptAt(now.plus(properties.getRetryBase()));
                reversal.setLastError(MatrimonySalesConstants.WAITING_FOR_SALE);
                reversal.setUpdatedAt(now);
                reversals.save(reversal);
                return false;
            }
            ledger.reverse(new FranchiseLedgerClient.Reversal(sale.getTenantId(), sale.getEventId(), reversal.getEventId(),
                    uamAuth.primaryApplicationCode(), Money.of(reversal.getAmount(), reversal.getCurrency())));
            log.info("matrimony.sale.reversal.posted eventId={} saleEventId={} tenantId={}", reversal.getEventId(), sale.getEventId(),
                    sale.getTenantId());
            return done(reversal, ReversalStatus.POSTED, now);
        } catch (RuntimeException e) {
            int failures = reversal.getAttempts();
            reversal.setAttempts(failures + 1);
            reversal.setNextAttemptAt(now.plus(MatrimonySaleKeys.backoff(failures, properties.getRetryBase(), properties.getRetryMax())));
            reversal.setLastError(MatrimonySaleKeys.truncate(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
            reversal.setUpdatedAt(now);
            reversals.save(reversal);
            log.warn("matrimony.sale.reversal.pending eventId={} attempts={} reason={}", reversal.getEventId(), reversal.getAttempts(),
                    e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Takes the refund off a sale never sent to the ledger; refunded in full it is cancelled (optimistic lock against the job). What is
     * taken off is always worked out again from the sale's applied reversals plus this one, so applying the same reversal twice (after
     * a crash between the two saves) takes nothing off twice.
     */
    private void takeOffPendingSale(MatrimonySale sale, MatrimonySaleReversal reversal, Instant now) {
        BigDecimal before = reversals.findBySaleEventId(sale.getEventId()).stream()
                .filter(r -> r.getStatus() == ReversalStatus.APPLIED_BEFORE_POSTING && !Objects.equals(r.getEventId(), reversal.getEventId()))
                .map(MatrimonySaleReversal::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refunded = before.add(reversal.getAmount()).min(sale.getAmount());
        sale.setRefundedAmount(refunded);
        if (refunded.compareTo(sale.getAmount()) >= 0) {
            sale.setStatus(PostingStatus.CANCELLED);
            sale.setNextAttemptAt(null);
        }
        sale.setUpdatedAt(now);
        sales.save(sale);
        log.info("matrimony.sale.refunded-before-posting eventId={} refunded={} status={}", sale.getEventId(), refunded, sale.getStatus());
    }

    private boolean done(MatrimonySaleReversal reversal, ReversalStatus status, Instant now) {
        reversal.setStatus(status);
        reversal.setPostedAt(now);
        reversal.setNextAttemptAt(null);
        reversal.setLastError(null);
        reversal.setUpdatedAt(now);
        reversals.save(reversal);
        return true;
    }

    /** The event id of the sale a payment made: a gateway purchase by its payment, an offline onboarding fee by its profile. */
    private static Optional<String> saleEventIdOf(PaymentTransaction transaction) {
        if (transaction.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE) {
            return transaction.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE && transaction.getProfileId() != null
                    ? Optional.of(MatrimonySaleKeys.offlineSaleEventId(transaction.getProfileId())) : Optional.empty();
        }
        return Optional.of(MatrimonySaleKeys.gatewaySaleEventId(transaction.getId()));
    }
}
