package com.matrimonial.api.service.franchise;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Books the success fee of a confirmed marriage to the franchise commission ledger and records how that went on the proposal.
 * The booking is idempotent on the proposal (the ledger event id is derived from it), so it is safe to repeat. A failed booking
 * leaves the proposal PENDING with the reason; the background retry tries again, and the confirmation itself is never undone.
 */
@Service
@RequiredArgsConstructor
public class FranchiseCommissionService {

    private static final Logger log = LoggerFactory.getLogger(FranchiseCommissionService.class);
    /** Added to the event id of the second customer's franchise share. */
    private static final String SIDE_B_SUFFIX = ":B";

    private final FranchiseLedgerClient ledger;
    private final FranchiseMatrimonyProperties properties;
    private final UamAuthProperties uamAuth;
    private final Clock clock;

    /** Tries to book the proposal's success fee and sets its commission status, error and posted time. The caller saves the proposal. */
    public void book(FranchiseProposal proposal) {
        BigDecimal fee = properties.getSuccessFeeAmount();
        // No success fee while the amount is zero; also nothing to book to when the organization served both customers itself.
        List<FeeShare> shares = fee == null || fee.signum() <= 0 ? List.of() : sharesOf(proposal, fee);
        if (shares.isEmpty()) {
            proposal.setCommissionStatus(CommissionStatus.NOT_REQUIRED);
            proposal.setCommissionError(null);
            return;
        }
        Instant now = clock.instant();
        try {
            // One posting per franchise, each with its own idempotent event id, so a retry after one failed books nothing twice.
            for (FeeShare share : shares) {
                ledger.post(new FranchiseLedgerClient.Posting(proposal.getTenantId(), share.franchiseId(),
                        FranchiseMatrimonyConstants.EVENT_ID_PREFIX + proposal.getId() + share.eventSuffix(),
                        FranchiseMatrimonyConstants.MARRIAGE_CONFIRMED_EVENT,
                        uamAuth.primaryApplicationCode(), Money.of(share.amount(), properties.getSuccessFeeCurrency()),
                        LocalDate.ofInstant(now, ZoneOffset.UTC), proposal.getCreatedBy(),
                        new FranchiseLedgerClient.Payment(FranchiseMatrimonyConstants.SUCCESS_FEE_PAYMENT_SOURCE, proposal.getCreatedBy())));
            }
            proposal.setCommissionStatus(CommissionStatus.POSTED);
            proposal.setCommissionPostedAt(now);
            proposal.setCommissionError(null);
        } catch (RuntimeException e) {
            // A boundary: the marriage is confirmed whatever the ledger says; keep the reason and let the retry try again.
            log.warn("franchise.commission.pending proposalId={} reason={}", proposal.getId(), e.getClass().getSimpleName());
            proposal.setCommissionStatus(CommissionStatus.PENDING);
            proposal.setCommissionError(truncate(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
        }
    }

    /** One franchise's part of the fee; the first customer's keeps the original event id, the second's adds a suffix. */
    private record FeeShare(String franchiseId, String eventSuffix, BigDecimal amount) {
    }

    /**
     * How the fee is shared: the whole fee to the one franchise involved, or, when the two customers are in different franchises, the
     * configured percentage to the second customer's franchise and the rest to the first's. Empty when no franchise is involved.
     */
    private List<FeeShare> sharesOf(FranchiseProposal proposal, BigDecimal fee) {
        String a = proposal.getFranchiseId();
        String b = proposal.getFranchiseBId();
        if (a == null && b == null) {
            return List.of();
        }
        if (b == null) {
            return List.of(new FeeShare(a, "", fee));
        }
        if (a == null) {
            return List.of(new FeeShare(b, SIDE_B_SUFFIX, fee));
        }
        int percent = Math.min(Math.max(properties.getSuccessFeeSideBPercent(), 0), 100);
        BigDecimal shareB = fee.multiply(BigDecimal.valueOf(percent)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal shareA = fee.subtract(shareB);
        List<FeeShare> shares = new ArrayList<>();
        if (shareA.signum() > 0) {
            shares.add(new FeeShare(a, "", shareA));
        }
        if (shareB.signum() > 0) {
            shares.add(new FeeShare(b, SIDE_B_SUFFIX, shareB));
        }
        return shares;
    }

    private static String truncate(String text) {
        return text.length() <= FranchiseMatrimonyConstants.MAX_ERROR_LENGTH ? text : text.substring(0, FranchiseMatrimonyConstants.MAX_ERROR_LENGTH);
    }
}
