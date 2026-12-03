package com.railcab.franchise.adapter.in.web;

import java.util.Map;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import com.railcab.franchise.application.NamedPlanUseCase;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;



import com.railcab.franchise.common.money.MoneyDefaults;
import com.railcab.franchise.common.money.Money;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.CoreRequests.CommissionPlanRequest;
import com.railcab.franchise.adapter.in.web.CoreRequests.FeeScheduleRequest;
import com.railcab.franchise.adapter.in.web.CoreRequests.PayoutRuleRequest;
import com.railcab.franchise.adapter.in.web.CoreRequests.ReferralPlanRequest;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.FeeScheduleUseCase;
import com.railcab.franchise.application.PayoutRuleUseCase;
import com.railcab.franchise.application.ReferralPlanUseCase;
import com.railcab.franchise.application.RuleResolveUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CashbackCondition;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * The money rules an administrator edits: fee schedule, commission plans, referral plans and payout rules, and the endpoint that
 * shows which rule applies. The organization and the caller always come from the token; who may call each endpoint is decided by the
 * gateway privilege catalogue. A rule in force is never rewritten: a new rate is a new row.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise money rules", description = "Fee schedule, commission plans, referral plans, payout rules and rule resolution.")
public class MoneyRuleController {

    private final FeeScheduleUseCase fees;
    private final CommissionPlanUseCase plans;
    private final ReferralPlanUseCase referrals;
    private final PayoutRuleUseCase payoutRules;
    private final RuleResolveUseCase resolver;
    private final CommonRequestMapper requestMapper;
    private final NamedPlanUseCase namedPlans;

    /** A controller without the named-plan catalogue: PLAN rules are saved without a name and shown without one. */
    public MoneyRuleController(FeeScheduleUseCase fees, CommissionPlanUseCase plans, ReferralPlanUseCase referrals, PayoutRuleUseCase payoutRules,
                               RuleResolveUseCase resolver, CommonRequestMapper requestMapper) {
        this(fees, plans, referrals, payoutRules, resolver, requestMapper, null);
    }

    /** @param namedPlans the catalogue that names the PLAN rules (fee, commission and referral plans that packages pick) */
    @Autowired
    public MoneyRuleController(FeeScheduleUseCase fees, CommissionPlanUseCase plans, ReferralPlanUseCase referrals, PayoutRuleUseCase payoutRules,
                               RuleResolveUseCase resolver, CommonRequestMapper requestMapper, NamedPlanUseCase namedPlans) {
        this.fees = fees;
        this.plans = plans;
        this.referrals = referrals;
        this.payoutRules = payoutRules;
        this.resolver = resolver;
        this.requestMapper = requestMapper;
        this.namedPlans = namedPlans;
    }

    // ---- fee schedule --------------------------------------------------------------------------------------------------------------

    @Operation(summary = "List the fee schedule", description = "Rows by scope (franchise, city and vertical, vertical, platform), newest version first. Filters are optional; activeOn keeps the rows in force that day.")
    @GetMapping("/fee-schedules")
    public CommonResponseObject listFees(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                         @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                         @RequestParam(required = false) String activeOn, @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(fees.list(CallerContext.tenant(), CoreWebMapper.filter(scopeLevel, franchiseId, cityCode, vertical, activeOn),
                new Paging.Query(page, size)).map(feeView(names(NamedPlanKind.FEE_SCHEDULE))));
    }

    @Operation(summary = "Read a fee schedule row", description = "One row of the organization by id (404 when there is none), so its add / change page can be reopened.")
    @GetMapping("/fee-schedules/{id}")
    public CommonResponseObject getFee(@PathVariable String id) {
        return CommonResponseObject.success(feeView(names(NamedPlanKind.FEE_SCHEDULE)).apply(fees.get(CallerContext.tenant(), id)));
    }

    @Operation(summary = "Add a fee schedule row", description = "A new fee is a new row; 409 when its period overlaps another row of the same scope. Payload is a FeeScheduleRequest.")
    @PostMapping("/fee-schedules")
    public ResponseEntity<CommonResponseObject> createFee(@Valid @RequestBody CommonRequestObject body) {
        FeeScheduleRequest r = requestMapper.requireRequestObject(body, FeeScheduleRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(feeView(names(NamedPlanKind.FEE_SCHEDULE)).apply(fees.create(CallerContext.tenant(), CallerContext.userId(), feeCommand(r)))));
    }

    @Operation(summary = "Change a fee schedule row", description = "A row that has not started can be edited; one in force can only get an end date; version is required. Payload is a FeeScheduleRequest (the scope fields are ignored).")
    @PutMapping("/fee-schedules/{id}")
    public CommonResponseObject updateFee(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        FeeScheduleRequest r = requestMapper.requireRequestObject(body, FeeScheduleRequest.class);
        return CommonResponseObject.success(feeView(names(NamedPlanKind.FEE_SCHEDULE)).apply(fees.update(CallerContext.tenant(), CallerContext.userId(), id, feeCommand(r))));
    }

    private FeeScheduleUseCase.Command feeCommand(FeeScheduleRequest r) {
        String currency = WebMoney.ruleCurrency(r.currency(), CoreWebMapper.amounts(r.terms()));
        RuleScope scope = registered(NamedPlanKind.FEE_SCHEDULE,
                CoreWebMapper.scope(r.scopeLevel(), r.franchiseId(), r.cityCode(), r.vertical(), null, null, r.planCode(), r.planName()), r.planName());
        return new FeeScheduleUseCase.Command(scope,
                CoreWebMapper.terms(r.terms(), currency), currency, r.maxAgents(), r.maxMembers(), CoreWebMapper.requiredDay(r.effectiveFrom(), "effectiveFrom"),
                CoreWebMapper.day(r.effectiveTo(), "effectiveTo"), r.version());
    }

    // ---- commission plans ----------------------------------------------------------------------------------------------------------

    @Operation(summary = "List commission plans", description = "Plans by scope, newest version first, with their lines.")
    @GetMapping("/commission-plans")
    public CommonResponseObject listPlans(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                          @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                          @RequestParam(required = false) String activeOn, @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(plans.list(CallerContext.tenant(), CoreWebMapper.filter(scopeLevel, franchiseId, cityCode, vertical, activeOn),
                new Paging.Query(page, size)).map(planView(names(NamedPlanKind.COMMISSION_PLAN))));
    }

    @Operation(summary = "Read a commission plan")
    @GetMapping("/commission-plans/{id}")
    public CommonResponseObject getPlan(@PathVariable String id) {
        return CommonResponseObject.success(planView(names(NamedPlanKind.COMMISSION_PLAN)).apply(plans.get(CallerContext.tenant(), id)));
    }

    @Operation(summary = "Add a commission plan", description = "The next version of its scope; 400 when the lines do not add up, 409 when its period overlaps another plan of the scope. Payload is a CommissionPlanRequest.")
    @PostMapping("/commission-plans")
    public ResponseEntity<CommonResponseObject> createPlan(@Valid @RequestBody CommonRequestObject body) {
        CommissionPlanRequest r = requestMapper.requireRequestObject(body, CommissionPlanRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(planView(names(NamedPlanKind.COMMISSION_PLAN)).apply(plans.create(CallerContext.tenant(), CallerContext.userId(), planCommand(r)))));
    }

    @Operation(summary = "Change a commission plan", description = "A plan that has not started can be edited; one in force can only get an end date; a new rate is a new plan. version is required. Payload is a CommissionPlanRequest (the scope fields are ignored).")
    @PutMapping("/commission-plans/{id}")
    public CommonResponseObject updatePlan(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        CommissionPlanRequest r = requestMapper.requireRequestObject(body, CommissionPlanRequest.class);
        return CommonResponseObject.success(planView(names(NamedPlanKind.COMMISSION_PLAN)).apply(plans.update(CallerContext.tenant(), CallerContext.userId(), id, planCommand(r))));
    }

    private static Object asView(Object rule) {
        return MoneyResponses.rule(rule);
    }

    private static CommissionPlanResponse view(CommissionPlanStore.Stored stored) {
        return CommissionPlanResponse.of(stored.plan(), stored.version());
    }

    private CommissionPlanUseCase.Command planCommand(CommissionPlanRequest r) {
        RuleScope scope = registered(NamedPlanKind.COMMISSION_PLAN, CoreWebMapper.scope(r.scopeLevel(), r.franchiseId(), r.cityCode(), r.vertical(),
                r.placeType(), r.countryCode(), r.planCode(), r.planName(), r.eventType()), r.planName());
        return new CommissionPlanUseCase.Command(scope,
                CoreWebMapper.requiredDay(r.effectiveFrom(), "effectiveFrom"), CoreWebMapper.day(r.effectiveTo(), "effectiveTo"),
                EnumParser.parseOrNull(GstTreatment.class, r.gstTreatment(), "gstTreatment"), r.gstRateBp(), CoreWebMapper.rounding(r.roundingMode()),
                EnumParser.parseOrNull(CommissionParty.class, r.remainderParty(), "remainderParty"),
                EnumParser.parseOrNull(CashbackCondition.class, r.cashbackCondition(), "cashbackCondition"),
                EnumParser.parseOrNull(CommissionParty.class, r.unearnedCashbackParty(), "unearnedCashbackParty"), r.agentMinBp(), r.agentMaxBp(),
                CoreWebMapper.lines(r.lines(), MoneyDefaults.currency()), r.version());
    }

    // ---- referral plans ------------------------------------------------------------------------------------------------------------

    @Operation(summary = "List referral plans", description = "Where none applies a referrer earns the default setting (0 unless changed).")
    @GetMapping("/referral-plans")
    public CommonResponseObject listReferrals(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                              @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                              @RequestParam(required = false) String activeOn, @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(referrals.list(CallerContext.tenant(), CoreWebMapper.filter(scopeLevel, franchiseId, cityCode, vertical, activeOn),
                new Paging.Query(page, size)).map(referralView(names(NamedPlanKind.REFERRAL_PLAN))));
    }

    @Operation(summary = "Read a referral plan", description = "One plan of the organization by id (404 when there is none).")
    @GetMapping("/referral-plans/{id}")
    public CommonResponseObject getReferral(@PathVariable String id) {
        return CommonResponseObject.success(referralView(names(NamedPlanKind.REFERRAL_PLAN)).apply(referrals.get(CallerContext.tenant(), id)));
    }

    @Operation(summary = "Add a referral plan", description = "Payload is a ReferralPlanRequest. 409 when the period overlaps another plan of the scope.")
    @PostMapping("/referral-plans")
    public ResponseEntity<CommonResponseObject> createReferral(@Valid @RequestBody CommonRequestObject body) {
        ReferralPlanRequest r = requestMapper.requireRequestObject(body, ReferralPlanRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(referralView(names(NamedPlanKind.REFERRAL_PLAN)).apply(referrals.create(CallerContext.tenant(), CallerContext.userId(), referralCommand(r)))));
    }

    @Operation(summary = "Change a referral plan", description = "A plan that has not started can be edited; one in force can only get an end date; version is required.")
    @PutMapping("/referral-plans/{id}")
    public CommonResponseObject updateReferral(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        ReferralPlanRequest r = requestMapper.requireRequestObject(body, ReferralPlanRequest.class);
        return CommonResponseObject.success(referralView(names(NamedPlanKind.REFERRAL_PLAN)).apply(referrals.update(CallerContext.tenant(), CallerContext.userId(), id, referralCommand(r))));
    }

    private ReferralPlanUseCase.Command referralCommand(ReferralPlanRequest r) {
        ReferralRate rate = new ReferralRate(EnumParser.parse(FeeValueType.class, r.valueType(), "valueType"), r.basisPoints() == null ? 0 : r.basisPoints(),
                WebMoney.deploymentValue(r.fixedAmount(), "fixedAmount"), WebMoney.deploymentValue(r.minAmount(), "minAmount"),
                WebMoney.deploymentValue(r.maxAmount(), "maxAmount"));
        RuleScope scope = registered(NamedPlanKind.REFERRAL_PLAN,
                CoreWebMapper.scope(r.scopeLevel(), r.franchiseId(), r.cityCode(), r.vertical(), null, null, r.planCode(), r.planName()), r.planName());
        return new ReferralPlanUseCase.Command(scope, rate,
                r.maxReferralsPerMember(), CoreWebMapper.requiredDay(r.effectiveFrom(), "effectiveFrom"), CoreWebMapper.day(r.effectiveTo(), "effectiveTo"),
                r.version());
    }

    // ---- named plans ---------------------------------------------------------------------------------------------------------------

    /** The scope a rule is saved under, after its named plan (if it is one) is created or renamed in the catalogue. */
    private RuleScope registered(NamedPlanKind kind, RuleScope scope, String planName) {
        return namedPlans == null ? scope : namedPlans.register(CallerContext.tenant(), CallerContext.userId(), kind, scope, planName);
    }

    /** Code to name of the organization's named plans of a kind (empty without the catalogue). */
    private Map<String, String> names(NamedPlanKind kind) {
        return namedPlans == null ? Map.of() : namedPlans.names(CallerContext.tenant(), kind);
    }

    private static NamedRuleView named(Object view, RuleScope scope, Map<String, String> names) {
        return new NamedRuleView(view, scope.level() == ScopeLevel.PLAN ? names.get(scope.planCode()) : null);
    }

    private static Function<FeeSchedule, NamedRuleView> feeView(Map<String, String> names) {
        return fee -> named(MoneyResponses.fee(fee), fee.scope(), names);
    }

    private static Function<CommissionPlanStore.Stored, NamedRuleView> planView(Map<String, String> names) {
        return stored -> named(view(stored), stored.plan().scope(), names);
    }

    private static Function<ReferralPlan, NamedRuleView> referralView(Map<String, String> names) {
        return plan -> named(MoneyResponses.referralPlan(plan), plan.scope(), names);
    }

    // ---- payout rules --------------------------------------------------------------------------------------------------------------

    @Operation(summary = "List payout rules", description = "Minimum payout and payout fee by scope.")
    @GetMapping("/payout-rules")
    public CommonResponseObject listPayoutRules(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                                @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                                @RequestParam(required = false) String activeOn, @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(payoutRules.list(CallerContext.tenant(), CoreWebMapper.filter(scopeLevel, franchiseId, cityCode, vertical, activeOn),
                new Paging.Query(page, size)).map(MoneyResponses::payoutRule));
    }

    @Operation(summary = "Read a payout rule", description = "One rule of the organization by id (404 when there is none).")
    @GetMapping("/payout-rules/{id}")
    public CommonResponseObject getPayoutRule(@PathVariable String id) {
        return CommonResponseObject.success(MoneyResponses.payoutRule(payoutRules.get(CallerContext.tenant(), id)));
    }

    @Operation(summary = "Add a payout rule", description = "Payload is a PayoutRuleRequest. 409 when the period overlaps another rule of the scope.")
    @PostMapping("/payout-rules")
    public ResponseEntity<CommonResponseObject> createPayoutRule(@Valid @RequestBody CommonRequestObject body) {
        PayoutRuleRequest r = requestMapper.requireRequestObject(body, PayoutRuleRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(MoneyResponses.payoutRule(payoutRules.create(CallerContext.tenant(), CallerContext.userId(), payoutCommand(r)))));
    }

    @Operation(summary = "Change a payout rule", description = "A rule that has not started can be edited; one in force can only get an end date; version is required.")
    @PutMapping("/payout-rules/{id}")
    public CommonResponseObject updatePayoutRule(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        PayoutRuleRequest r = requestMapper.requireRequestObject(body, PayoutRuleRequest.class);
        return CommonResponseObject.success(MoneyResponses.payoutRule(payoutRules.update(CallerContext.tenant(), CallerContext.userId(), id, payoutCommand(r))));
    }

    private static PayoutRuleUseCase.Command payoutCommand(PayoutRuleRequest r) {
        Money[] fee = CoreWebMapper.amounts(r.fee());
        Money[] amounts = java.util.Arrays.copyOf(fee, fee.length + 1);
        amounts[fee.length] = r.minimumAmount();
        String currency = WebMoney.ruleCurrency(r.currency(), amounts);
        return new PayoutRuleUseCase.Command(CoreWebMapper.scope(r.scopeLevel(), r.franchiseId(), r.cityCode(), r.vertical()),
                WebMoney.valueIn(r.minimumAmount(), currency, "minimumAmount"), CoreWebMapper.terms(r.fee(), currency), currency, CoreWebMapper.requiredDay(r.effectiveFrom(), "effectiveFrom"),
                CoreWebMapper.day(r.effectiveTo(), "effectiveTo"), r.version());
    }

    // ---- which rule applies --------------------------------------------------------------------------------------------------------

    @Operation(summary = "Show the rule in force", description = "Resolves the rule that applies for a franchise, city and vertical on a day, and says which scope it came from. Most specific wins: franchise, city and vertical, vertical, platform; a commission plan also has a place-type level between the city and the vertical (see franchise.commission.place-type-tier.mode: tierMode, tierScope and tierRule show what that level finds, and in SHADOW mode it is not the applied plan). placeType and countryCode simulate a place; without them the place the franchise covers for the vertical is used. 404 when none is in force.")
    @GetMapping("/rules/resolve")
    public CommonResponseObject resolve(@RequestParam String kind, @RequestParam(required = false) String franchiseId,
                                        @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                        @RequestParam(required = false) String date, @RequestParam(required = false) String placeType,
                                        @RequestParam(required = false) String countryCode) {
        RuleResolveUseCase.Resolution resolution = resolver.resolve(CallerContext.tenant(),
                EnumParser.parse(RuleResolveUseCase.Kind.class, kind, "kind"), franchiseId, cityCode, vertical, CoreWebMapper.day(date, "date"),
                CoreWebMapper.place(placeType, countryCode));
        return CommonResponseObject.success(new RuleResolveUseCase.Resolution(resolution.kind(), resolution.date(), resolution.scope(),
                asView(resolution.rule()), resolution.tierMode(), resolution.tierScope(), asView(resolution.tierRule())));
    }
}
