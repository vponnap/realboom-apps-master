package com.railcab.franchise.adapter.in.web;

import java.math.BigDecimal;
import java.time.LocalDate;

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

import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.PlanView;
import com.railcab.franchise.application.DriverSubscriptionPlanUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.common.money.PositiveMoney;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

/**
 * Driver subscription plans of the session's organization (D5): organization-wide plans and plans for one of its franchises. Managed
 * by organization admins; franchise owners do not manage plans in this release. Privileges DRIVER_SUBSCRIPTION_PLAN_LIST,
 * DRIVER_SUBSCRIPTION_PLAN_CREATE and DRIVER_SUBSCRIPTION_PLAN_UPDATE are enforced at the gateway.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/driver-subscription-plans")
@Tag(name = "Driver subscription plans", description = "What drivers pay per day, week or month to go online, and the cashback they get back.")
public class DriverSubscriptionPlanController {

    private final DriverSubscriptionPlanUseCase plans;
    private final CommonRequestMapper requestMapper;

    public DriverSubscriptionPlanController(DriverSubscriptionPlanUseCase plans, CommonRequestMapper requestMapper) {
        this.plans = plans;
        this.requestMapper = requestMapper;
    }

    /**
     * A new plan ({@code POST}) or a change ({@code PUT}: {@code franchiseId} and {@code period} are ignored, {@code version} is
     * required). {@code price} is {@code {code, value}}; {@code cashbackPercent} defaults to 50.
     */
    public record PlanRequest(@Size(max = 64) String franchiseId, @Size(max = 100) String name, SubscriptionPeriod period,
                              @PositiveMoney Money price, @DecimalMin("0") @DecimalMax("100") BigDecimal cashbackPercent, Boolean active,
                              LocalDate effectiveFrom, LocalDate effectiveTo, Long version) {
    }

    @Operation(summary = "List driver subscription plans", description = "The organization's plans (and its franchises'), optionally one franchise's and the switched-off ones too.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String franchiseId,
                                     @RequestParam(defaultValue = "false") boolean includeInactive) {
        return CommonResponseObject.success(plans.list(CallerContext.tenant(), franchiseId, includeInactive).stream().map(PlanView::of).toList());
    }

    @Operation(summary = "Add a driver subscription plan", description = "For the whole organization, or for one of its franchises (404 when it is not the organization's). Payload is a PlanRequest.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject body) {
        PlanRequest r = requestMapper.requireRequestObject(body, PlanRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(PlanView.of(
                plans.create(CallerContext.tenant(), CallerContext.userId(), command(r)))));
    }

    @Operation(summary = "Change a driver subscription plan", description = "Name, price, cashback, active state and dates; the new price applies from each driver's next charge. 409 when the version is stale. Payload is a PlanRequest.")
    @PutMapping("/{planId}")
    public CommonResponseObject update(@PathVariable String planId, @Valid @RequestBody CommonRequestObject body) {
        PlanRequest r = requestMapper.requireRequestObject(body, PlanRequest.class);
        return CommonResponseObject.success(PlanView.of(plans.update(CallerContext.tenant(), CallerContext.userId(), planId, command(r))));
    }

    private static DriverSubscriptionPlanUseCase.Command command(PlanRequest r) {
        return new DriverSubscriptionPlanUseCase.Command(r.franchiseId(), r.name(), r.period(), r.price() == null ? null : r.price().value(),
                r.price() == null ? null : r.price().code(), r.cashbackPercent(), r.active(), r.effectiveFrom(), r.effectiveTo(), r.version());
    }
}
