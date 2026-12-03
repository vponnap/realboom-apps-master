package com.railcab.franchise.adapter.in.web;

import com.railcab.franchise.domain.named.NamedPlanKind;

import java.util.Map;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.application.AgentDealUseCase.DealSheet;
import com.railcab.franchise.application.AgentDealUseCase.MyDeals;
import com.railcab.franchise.application.LedgerQueryUseCase.Statement;
import com.railcab.franchise.application.SaleSplitUseCase.Split;
import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.deal.AgentDeal;
import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.PayoutCycle;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.payout.PayoutStatus;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;

/**
 * How the API shows the franchise records that carry amounts: the same fields as the records, every amount as a {@link Money}
 * ({@code {code, value}}) in the currency stored with it. A record whose currency described only its amounts loses its separate
 * {@code currency} field (it is inside each amount); a rule that applies in a currency of its own (fee schedule, payout rule,
 * package template) keeps it, because it also matters when the rule has no amount (a percentage fee). Amounts kept without a
 * currency of their own (commission and referral plans, the agent deal settings) are in the deployment currency.
 */
final class MoneyResponses {

    private MoneyResponses() {
    }

    /** A fee: a fixed amount or basis points of a base, an optional range and the GST treatment. */
    record FeeTermsView(FeeValueType feeType, Money fixedAmount, Integer percentageBp, PercentageBase percentageBase, Money minAmount,
                        Money maxAmount, GstTreatment gstTreatment, Integer gstRateBp) {
    }

    /** What a referrer earns: basis points or a fixed amount, optionally inside a range. */
    record ReferralRateView(FeeValueType valueType, int basisPoints, Money fixedAmount, Money minAmount, Money maxAmount) {
    }

    /** One party's line of a commission plan. */
    record PlanLineView(CommissionParty party, FeeValueType valueType, int basisPoints, Money fixedAmount, Money minAmount, Money maxAmount,
                        boolean active) {
    }

    /** A fee schedule row; {@code currency} is the currency the fee applies in. */
    record FeeScheduleView(String id, String tenantId, RuleScope scope, FeeTermsView terms, String currency, Integer maxAgents, Integer maxMembers,
                           int scheduleVersion, LocalDate effectiveFrom, LocalDate effectiveTo, long version) {
    }

    /** A referral plan. */
    record ReferralPlanView(String id, String tenantId, RuleScope scope, ReferralRateView rate, int levels, Integer maxReferralsPerMember,
                            int ruleVersion, LocalDate effectiveFrom, LocalDate effectiveTo, long version) {
    }

    /** A payout rule; {@code currency} is the currency of the payouts it applies to. */
    record PayoutRuleView(String id, String tenantId, RuleScope scope, Money minimumAmount, FeeTermsView fee, String currency, int ruleVersion,
                          LocalDate effectiveFrom, LocalDate effectiveTo, long version) {
    }

    /** A payout request with its fee and what is paid. */
    record PayoutRequestView(String id, String tenantId, String franchiseId, CommissionParty party, String partyUserId, Money amount,
                             Money feeNet, Money feeGst, Money feeGross, Money payable, PayoutStatus status, String requestedBy,
                             String approvedBy, Instant decidedAt, String decisionNote, String ruleId, Integer ruleVersion, String gatewayRef,
                             String failureReason, Instant createdAt, long version) {
    }

    /** A package template: the named plans it picks (code and name; null for none: the rules that apply). */
    record PackageTemplateView(String id, String tenantId, String name, String applicationCode, String description, boolean active,
                               String placeType, String feePlanCode, String feePlanName, String commissionPlanCode, String commissionPlanName,
                               String referralPlanCode, String referralPlanName, long version) {
    }

    /** One version of an agent's deal. */
    record AgentDealView(String id, String tenantId, String franchiseId, String applicationCode, String agentUserId, int dealVersion, int rateBp,
                         Money minimumPayoutAmount, Money payoutFeeAmount, PayoutCycle payoutCycle, LocalDate effectiveFrom, int noticeDays,
                         String announcedBy, Instant announcedAt) {
    }

    /** One agent's deal for one application: in effect, announced and past versions. */
    record DealSheetView(String franchiseId, String applicationCode, String agentUserId, AgentDealView current, List<AgentDealView> upcoming,
                         List<AgentDealView> history) {
    }

    /** The platform rules of agent deals. */
    record AgentDealSettingsView(int minRateBp, int maxRateBp, int noticeDays, Money defaultMinimumPayout, Money defaultPayoutFee,
                                 PayoutCycle defaultPayoutCycle) {
    }

    /** The signed-in agent's own deals, the platform rules and their latest earnings. */
    record MyDealsView(List<DealSheetView> deals, AgentDealSettingsView rules, List<LedgerEntryView> recentEarnings) {
    }

    /** One ledger entry. */
    record LedgerEntryView(String id, String tenantId, String franchiseId, String eventId, String eventType, CommissionParty party,
                           String partyRef, Money amount, String planId, int planVersion, Instant postedAt, String reversesEntryId) {
    }

    /** One party's total in one currency. */
    record StatementLineView(CommissionParty party, Money amount, long entries) {
    }

    /** Per currency: net, GST and gross. */
    record StatementSummaryView(Money net, Money gst, Money gross) {
    }

    /** The statement for a period. */
    record StatementView(String franchiseId, LocalDate fromDay, LocalDate toDay, List<StatementLineView> lines,
                         List<StatementSummaryView> summaries) {
    }

    /** One application of a franchise with its fee. */
    record ApplicationResponse(String applicationCode, int agentLimit, int agentCount, Money fee, String locationId, String locationName) {
    }

    /**
     * A franchise with its applications. {@code activeInDirectOrganization} is true when the franchise is still ACTIVE although
     * its organization now runs its sales itself (DIRECT today): an administrator should close it (nothing is closed
     * automatically). It is false whenever the model was not read (answers other than the list and the detail, or UAM down).
     */
    record FranchiseResponse(String unitId, String code, String name, String ownerUserId, String status, int totalAgentLimit,
                             int totalAgentCount, List<ApplicationResponse> applications, Instant createdAt, String ownerName,
                             String ownerEmail, String onboardingStatus, boolean activeInDirectOrganization) {
    }

    /** A franchise plan with its fee. */
    record FranchisePlanView(String id, String applicationCode, String countryCode, String countryName, String stateCode, String stateName,
                             String city, String districtCode, int agentLimit, Money fee, PlanScope scope, String locationId,
                             LocationType locationType, LocationLevel locationLevel, LocationType scopeType, String scopeLocationId,
                             String districtName, List<LocationRef> chain) {
    }

    /**
     * The plans; {@code defaultCurrency} is the deployment's currency setting (used when a plan names none), not an amount's, and
     * {@code agentWalletMultiplier} a plain multiplier.
     */
    record FranchisePlansView(String defaultCurrency, List<FranchisePlanView> plans, List<String> countries, int page, int size,
                              long totalElements, BigDecimal agentWalletMultiplier) {
    }

    /** One party's share of a sale. */
    record ShareView(CommissionParty party, Money amount) {
    }

    /** How a sale is split, in the sale's currency. */
    record SplitView(String planId, int planVersion, ScopeLevel scopeLevel, Money gross, Money gst, List<ShareView> shares, Money platformFee,
                     Money providerShare, String franchiseId) {
    }

    // ---- mapping ---------------------------------------------------------------------------------------------------------------------

    static FeeTermsView terms(FeeTerms t, String currency) {
        if (t == null) {
            return null;
        }
        return new FeeTermsView(t.feeType(), WebMoney.money(t.fixedAmount(), currency), t.percentageBp(), t.percentageBase(),
                WebMoney.money(t.minAmount(), currency), WebMoney.money(t.maxAmount(), currency), t.gstTreatment(), t.gstRateBp());
    }

    static ReferralRateView referral(ReferralRate r, String currency) {
        if (r == null) {
            return null;
        }
        return new ReferralRateView(r.valueType(), r.basisPoints(), WebMoney.money(r.fixedAmount(), currency), WebMoney.money(r.minAmount(), currency),
                WebMoney.money(r.maxAmount(), currency));
    }

    static List<PlanLineView> lines(List<PlanLine> lines, String currency) {
        return lines == null ? List.of() : lines.stream().map(l -> new PlanLineView(l.party(), l.valueType(), l.basisPoints(),
                WebMoney.money(l.fixedAmount(), currency), WebMoney.money(l.minAmount(), currency), WebMoney.money(l.maxAmount(), currency),
                l.active())).toList();
    }

    static FeeScheduleView fee(FeeSchedule f) {
        return new FeeScheduleView(f.id(), f.tenantId(), f.scope(), terms(f.terms(), f.currency()), f.currency(), f.maxAgents(), f.maxMembers(),
                f.scheduleVersion(), f.effectiveFrom(), f.effectiveTo(), f.version());
    }

    /** A referral plan; its amounts are kept in the deployment currency. */
    static ReferralPlanView referralPlan(ReferralPlan p) {
        return new ReferralPlanView(p.id(), p.tenantId(), p.scope(), referral(p.rate(), null), p.levels(), p.maxReferralsPerMember(),
                p.ruleVersion(), p.effectiveFrom(), p.effectiveTo(), p.version());
    }

    static PayoutRuleView payoutRule(PayoutRule r) {
        return new PayoutRuleView(r.id(), r.tenantId(), r.scope(), WebMoney.money(r.minimumAmount(), r.currency()), terms(r.fee(), r.currency()),
                r.currency(), r.ruleVersion(), r.effectiveFrom(), r.effectiveTo(), r.version());
    }

    static PayoutRequestView payout(PayoutRequest p) {
        String c = p.currency();
        return new PayoutRequestView(p.id(), p.tenantId(), p.franchiseId(), p.party(), p.partyUserId(), WebMoney.money(p.amount(), c),
                WebMoney.money(p.feeNet(), c), WebMoney.money(p.feeGst(), c), WebMoney.money(p.feeGross(), c), WebMoney.money(p.payable(), c),
                p.status(), p.requestedBy(), p.approvedBy(), p.decidedAt(), p.decisionNote(), p.ruleId(), p.ruleVersion(), p.gatewayRef(),
                p.failureReason(), p.createdAt(), p.version());
    }

    /**
     * A template with the names of the plans it picks.
     *
     * @param names code to name of the organization's named plans, per kind
     */
    static PackageTemplateView template(PackageTemplate t, Map<NamedPlanKind, Map<String, String>> names) {
        String fee = t.plans().feePlanCode();
        String commission = t.plans().commissionPlanCode();
        String referral = t.plans().referralPlanCode();
        return new PackageTemplateView(t.id(), t.tenantId(), t.name(), t.applicationCode(), t.description(), t.active(),
                t.placeType() == null ? null : t.placeType().name(), fee, planName(names, NamedPlanKind.FEE_SCHEDULE, fee), commission, planName(names, NamedPlanKind.COMMISSION_PLAN, commission),
                referral, planName(names, NamedPlanKind.REFERRAL_PLAN, referral), t.version());
    }

    private static String planName(Map<NamedPlanKind, Map<String, String>> names, NamedPlanKind kind, String code) {
        return code == null || names == null ? null : names.getOrDefault(kind, Map.of()).get(code);
    }

    static AgentDealView deal(AgentDeal d) {
        if (d == null) {
            return null;
        }
        return new AgentDealView(d.id(), d.tenantId(), d.franchiseId(), d.applicationCode(), d.agentUserId(), d.dealVersion(), d.rateBp(),
                WebMoney.money(d.minimumPayoutAmount(), d.currency()), WebMoney.money(d.payoutFeeAmount(), d.currency()), d.payoutCycle(),
                d.effectiveFrom(), d.noticeDays(), d.announcedBy(), d.announcedAt());
    }

    static DealSheetView sheet(DealSheet s) {
        return new DealSheetView(s.franchiseId(), s.applicationCode(), s.agentUserId(), deal(s.current()),
                s.upcoming() == null ? List.of() : s.upcoming().stream().map(MoneyResponses::deal).toList(),
                s.history() == null ? List.of() : s.history().stream().map(MoneyResponses::deal).toList());
    }

    static MyDealsView myDeals(MyDeals m) {
        AgentDealSettings r = m.rules();
        AgentDealSettingsView rules = r == null ? null : new AgentDealSettingsView(r.minRateBp(), r.maxRateBp(), r.noticeDays(),
                WebMoney.money(r.defaultMinimumPayout(), null), WebMoney.money(r.defaultPayoutFee(), null), r.defaultPayoutCycle());
        return new MyDealsView(m.deals() == null ? List.of() : m.deals().stream().map(MoneyResponses::sheet).toList(), rules,
                m.recentEarnings() == null ? List.of() : m.recentEarnings().stream().map(MoneyResponses::entry).toList());
    }

    static LedgerEntryView entry(LedgerEntry e) {
        return new LedgerEntryView(e.id(), e.tenantId(), e.franchiseId(), e.eventId(), e.eventType(), e.party(), e.partyRef(),
                WebMoney.money(e.amount(), e.currency()), e.planId(), e.planVersion(), e.postedAt(), e.reversesEntryId());
    }

    static StatementView statement(Statement s) {
        return new StatementView(s.franchiseId(), s.fromDay(), s.toDay(),
                s.lines().stream().map(l -> new StatementLineView(l.party(), WebMoney.money(l.amount(), l.currency()), l.entries())).toList(),
                s.summaries().stream().map(t -> new StatementSummaryView(WebMoney.money(t.net(), t.currency()),
                        WebMoney.money(t.gst(), t.currency()), WebMoney.money(t.gross(), t.currency()))).toList());
    }

    static ApplicationResponse application(ApplicationView a) {
        return new ApplicationResponse(a.applicationCode(), a.agentLimit(), a.agentCount(), WebMoney.money(a.fee(), a.currency()), a.locationId(),
                a.locationName());
    }

    static FranchiseResponse franchise(FranchiseView f) {
        return franchise(f, false);
    }

    /** @param organizationDirect true when the organization is DIRECT today; only ACTIVE franchises are then flagged */
    static FranchiseResponse franchise(FranchiseView f, boolean organizationDirect) {
        return new FranchiseResponse(f.unitId(), f.code(), f.name(), f.ownerUserId(), f.status(), f.totalAgentLimit(), f.totalAgentCount(),
                f.applications() == null ? List.of() : f.applications().stream().map(MoneyResponses::application).toList(), f.createdAt(),
                f.ownerName(), f.ownerEmail(), f.onboardingStatus(), organizationDirect && f.active());
    }

    static List<FranchiseResponse> franchises(List<FranchiseView> list) {
        return franchises(list, false);
    }

    static List<FranchiseResponse> franchises(List<FranchiseView> list, boolean organizationDirect) {
        return list.stream().map(f -> franchise(f, organizationDirect)).toList();
    }

    static FranchisePlanView plan(FranchisePlan p) {
        if (p == null) {
            return null;
        }
        return new FranchisePlanView(p.id(), p.applicationCode(), p.countryCode(), p.countryName(), p.stateCode(), p.stateName(), p.city(),
                p.districtCode(), p.agentLimit(), WebMoney.money(p.fee(), p.currency()), p.scope(), p.locationId(), p.locationType(),
                p.locationLevel(), p.scopeType(), p.scopeLocationId(), p.districtName(), p.chain());
    }

    static FranchisePlansView plans(FranchisePlans p) {
        return new FranchisePlansView(p.defaultCurrency(), p.plans().stream().map(MoneyResponses::plan).toList(), p.countries(), p.page(),
                p.size(), p.totalElements(), p.agentWalletMultiplier());
    }

    static SplitView split(Split s, String currency) {
        return new SplitView(s.planId(), s.planVersion(), s.scopeLevel(), WebMoney.money(s.gross(), currency), WebMoney.money(s.gst(), currency),
                s.shares().stream().map(sh -> new ShareView(sh.party(), WebMoney.money(sh.amount(), currency))).toList(),
                WebMoney.money(s.platformFee(), currency), WebMoney.money(s.providerShare(), currency), s.franchiseId());
    }

    /** A rule found by the resolver, shown with its amounts as {@code {code, value}}; anything else as it is. */
    static Object rule(Object rule) {
        if (rule instanceof CommissionPlan plan) {
            return CommissionPlanResponse.of(plan, null);
        }
        if (rule instanceof FeeSchedule fee) {
            return fee(fee);
        }
        if (rule instanceof ReferralPlan referral) {
            return referralPlan(referral);
        }
        if (rule instanceof PayoutRule payoutRule) {
            return payoutRule(payoutRule);
        }
        return rule;
    }
}
