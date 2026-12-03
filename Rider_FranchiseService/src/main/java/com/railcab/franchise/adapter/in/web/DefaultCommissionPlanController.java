package com.railcab.franchise.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.DefaultCommissionPlansUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.rule.RuleScope;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * "Apply default plans" of the session's organization (D8, D9): the franchise-model ride and driver subscription plans it does not
 * have yet. Privilege COMMISSION_PLAN_DEFAULTS_CREATE is enforced at the gateway.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/commission-plans/defaults")
@Tag(name = "Commission plans", description = "Who gets what of each sale.")
public class DefaultCommissionPlanController {

    private final DefaultCommissionPlansUseCase defaults;
    private final CommonRequestMapper requestMapper;

    public DefaultCommissionPlanController(DefaultCommissionPlansUseCase defaults, CommonRequestMapper requestMapper) {
        this.defaults = defaults;
        this.requestMapper = requestMapper;
    }

    /** Optional values: the first day (yyyy-MM-dd, default today), the driver's share of a ride and the owner's share of a subscription. */
    public record DefaultPlansRequest(
            @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = "must be a day written yyyy-MM-dd") String effectiveFrom,
            @Min(0) @Max(10000) Integer rideProviderBp,
            @Min(0) @Max(10000) Integer subscriptionOwnerBp) {
    }

    /** One default plan: its scope, CREATED or EXISTING, and the new plan's id (null when an existing plan was kept). */
    public record DefaultPlanView(RuleScope scope, String outcome, String planId) {
    }

    @Operation(summary = "Apply the default plans",
            description = "Creates the franchise-model plans the organization does not have yet: the ride app's DRIVER_SUBSCRIPTION plan for "
                    + "company-run drivers (platform 100%) and, per active franchise of the ride app, a RIDE_COMPLETED plan (driver "
                    + "rideProviderBp, default 100%; skipped when the franchise has its own ride plan) and a DRIVER_SUBSCRIPTION plan (owner "
                    + "subscriptionOwnerBp, default 50%; the platform has the rest). Safe to repeat: a scope that has a plan keeps it "
                    + "(EXISTING). Payload is a DefaultPlansRequest (may be empty).")
    @PostMapping
    public CommonResponseObject apply(@Valid @RequestBody CommonRequestObject body) {
        DefaultPlansRequest r = body == null || body.getRequestObject() == null ? new DefaultPlansRequest(null, null, null)
                : requestMapper.requireRequestObject(body, DefaultPlansRequest.class);
        List<DefaultPlanView> views = defaults.apply(CallerContext.tenant(), CallerContext.userId(), new DefaultCommissionPlansUseCase.Command(
                        CoreWebMapper.day(r.effectiveFrom(), "effectiveFrom"), r.rideProviderBp(), r.subscriptionOwnerBp()))
                .stream().map(result -> new DefaultPlanView(result.scope(), result.outcome().name(), result.planId())).toList();
        return CommonResponseObject.success(views);
    }
}
