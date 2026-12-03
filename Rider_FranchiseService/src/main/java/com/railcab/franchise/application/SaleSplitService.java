package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionBreakdown;
import com.railcab.franchise.domain.commission.CommissionCalculator;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.rule.ScopeResolver.Resolved;

/**
 * Splits a sale by the commission plan in force for it: the franchise's plan when a franchise operates the sale, else the
 * organization's city + vertical, vertical or platform plan (the rule precedence of {@link RuleResolver}). No referrer and the
 * cashback earned: what remains is a plain "who gets what" of the sale. When the sale names its provider and the provider is an active
 * DRIVER member of a franchise for the vertical, that franchise's plan applies instead of the named franchise's (D9), exactly as the
 * ledger posting of the same sale does, so the split and the booking agree.
 */
@Service
public class SaleSplitService implements SaleSplitUseCase {

    private final RuleResolver rules;
    private final PostingFranchiseUseCase postingFranchises;

    /** Without the driver's franchise: the franchise the sale names is the one whose plan applies. */
    public SaleSplitService(RuleResolver rules) {
        this(rules, null);
    }

    @Autowired
    public SaleSplitService(RuleResolver rules, PostingFranchiseUseCase postingFranchises) {
        this.rules = rules;
        this.postingFranchises = postingFranchises;
    }

    @Override
    public Split split(SaleQuery query) {
        String tenant = requireText(query.tenantId(), "Organization");
        String vertical = requireText(query.vertical(), "Vertical");
        if (query.occurredOn() == null) {
            throw FranchiseException.invalid("The day of the sale is required");
        }
        String franchise = postingFranchises == null ? blankToNull(query.franchiseId())
                : postingFranchises.franchiseOf(tenant, vertical, query.franchiseId(), query.providerUserId());
        Resolved<CommissionPlan> found = rules.commissionPlan(tenant, franchise, blankToNull(query.cityCode()), vertical, query.occurredOn(),
                        blankToNull(query.eventType()))
                .orElseThrow(() -> FranchiseException.notFound("No commission plan for " + vertical + " on " + query.occurredOn()));
        CommissionPlan plan = found.rule();
        CommissionBreakdown breakdown = CommissionCalculator.calculate(plan, query.gross(), false, ReferralRate.NONE, true);
        List<Share> shares = breakdown.allocations().stream().map(a -> new Share(a.party(), a.amount())).toList();
        return new Split(plan.id(), plan.version(), found.scope().level(), breakdown.gross(), breakdown.gst(), shares,
                shareOf(shares, CommissionParty.PLATFORM), shareOf(shares, CommissionParty.PROVIDER), franchise);
    }

    private static BigDecimal shareOf(List<Share> shares, CommissionParty party) {
        return shares.stream().filter(s -> s.party() == party).map(Share::amount)
                .reduce(BigDecimal.ZERO.setScale(CommissionConstants.MONEY_SCALE), BigDecimal::add);
    }

    private static String requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
