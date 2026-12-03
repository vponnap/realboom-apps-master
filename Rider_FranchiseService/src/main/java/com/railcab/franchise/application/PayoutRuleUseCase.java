package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Payout rules: the smallest payout and the payout fee, per scope and period. Where none applies any amount above zero can be requested, free of fee. */
public interface PayoutRuleUseCase {

    /**
     * @param scope         where it applies (ignored when changing a rule)
     * @param minimumAmount smallest request; none when null
     * @param fee           the payout fee (percentage fees are of PAYOUT_AMOUNT); none when null
     * @param currency      ISO code; the franchise currency setting when blank
     * @param version       the rule version the caller saw; required when changing a rule
     */
    record Command(RuleScope scope, BigDecimal minimumAmount, FeeTermsDraft fee, String currency, LocalDate effectiveFrom, LocalDate effectiveTo,
                   Long version) {
    }

    PayoutRule create(String tenantId, String actorUserId, Command command);

    PayoutRule update(String tenantId, String actorUserId, String id, Command command);

    /** One rule of the organization, so a form can be reopened by its id. @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is none */
    PayoutRule get(String tenantId, String id);

    Paging.Result<PayoutRule> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
