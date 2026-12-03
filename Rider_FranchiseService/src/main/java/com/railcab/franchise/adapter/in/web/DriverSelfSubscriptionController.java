package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.ChargeView;
import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.MeView;
import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.PageView;
import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.PlanView;
import com.railcab.franchise.application.DriverSubscriptionUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A driver's own subscription (self-service, signed in only; not in the privilege catalogue and under no wildcard MANAGE path). The
 * driver and the organization are always the token's subject and organization, never anything in the request.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/drivers/me/subscription")
@Tag(name = "My driver subscription", description = "The signed-in driver's plan, renewal, cashback and history.")
public class DriverSelfSubscriptionController {

    private final DriverSubscriptionUseCase subscriptions;
    private final CommonRequestMapper requestMapper;

    public DriverSelfSubscriptionController(DriverSubscriptionUseCase subscriptions, CommonRequestMapper requestMapper) {
        this.subscriptions = subscriptions;
        this.requestMapper = requestMapper;
    }

    /** The plan to subscribe to (one of {@code GET .../plans}). */
    public record SubscribeRequest(@NotBlank @Size(max = 64) String planId) {
    }

    /** Whether the subscription renews by itself at the end of each period. */
    public record AutoRenewRequest(@NotNull Boolean autoRenew) {
    }

    @Operation(summary = "My subscription", description = "Whether a subscription is needed to go online, whether mine covers now (and until when), why not, my plan, the plan I switch to next and my last charge with its cashback.")
    @GetMapping
    public CommonResponseObject me() {
        return CommonResponseObject.success(MeView.of(subscriptions.overview(CallerContext.tenant(), driver())));
    }

    @Operation(summary = "The plans I can choose", description = "One per period: my franchise's plan where it has one, otherwise my organization's.")
    @GetMapping("/plans")
    public CommonResponseObject plans() {
        return CommonResponseObject.success(subscriptions.plansFor(CallerContext.tenant(), driver()).stream().map(PlanView::of).toList());
    }

    @Operation(summary = "Subscribe or change plan", description = "Without a subscription that covers now, the first period is charged at once from my earnings (what they do not cover becomes dues); when that would take my dues over the limit the answer is the subscription BLOCKED_DUES (reason DUES_LIMIT). With one, the new plan starts at the next renewal. 404 when the plan is not open to me. Payload is a SubscribeRequest.")
    @PostMapping
    public CommonResponseObject subscribe(@Valid @RequestBody CommonRequestObject body) {
        SubscribeRequest r = requestMapper.requireRequestObject(body, SubscribeRequest.class);
        return CommonResponseObject.success(MeView.of(subscriptions.subscribe(CallerContext.tenant(), driver(), r.planId())));
    }

    @Operation(summary = "Switch auto-renew on or off", description = "Off, the subscription ends with its paid period. 404 without a subscription. Payload is an AutoRenewRequest.")
    @PutMapping("/auto-renew")
    public CommonResponseObject autoRenew(@Valid @RequestBody CommonRequestObject body) {
        AutoRenewRequest r = requestMapper.requireRequestObject(body, AutoRenewRequest.class);
        return CommonResponseObject.success(MeView.of(subscriptions.setAutoRenew(CallerContext.tenant(), driver(), r.autoRenew())));
    }

    @Operation(summary = "My charges", description = "Latest period first, with each charge's cashback (pending or credited).")
    @GetMapping("/history")
    public CommonResponseObject history(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(PageView.of(subscriptions.history(CallerContext.tenant(), driver(), new Paging.Query(page, size)),
                ChargeView::of));
    }

    private static String driver() {
        String userId = CallerContext.userId();
        if (userId == null || userId.isBlank()) {
            throw FranchiseException.forbidden("Sign in to see your subscription");
        }
        return userId;
    }
}
