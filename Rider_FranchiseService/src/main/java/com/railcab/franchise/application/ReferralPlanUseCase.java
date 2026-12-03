package com.railcab.franchise.application;

import java.time.LocalDate;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Referral plans: what a referrer earns, per scope and period. Where none applies a referrer earns the default setting (0 unless changed). */
public interface ReferralPlanUseCase {

    /**
     * @param scope   where it applies (ignored when changing a plan)
     * @param version the plan version the caller saw; required when changing a plan
     */
    record Command(RuleScope scope, ReferralRate rate, Integer maxReferralsPerMember, LocalDate effectiveFrom, LocalDate effectiveTo, Long version) {
    }

    ReferralPlan create(String tenantId, String actorUserId, Command command);

    ReferralPlan update(String tenantId, String actorUserId, String id, Command command);

    /** One plan of the organization, so a form can be reopened by its id. @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when there is none */
    ReferralPlan get(String tenantId, String id);

    Paging.Result<ReferralPlan> list(String tenantId, ScopeFilter filter, Paging.Query page);
}
