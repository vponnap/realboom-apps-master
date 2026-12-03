package com.railcab.franchise.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.ChargeView;
import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.PageView;
import com.railcab.franchise.application.DriverSubscriptionUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Drivers' subscriptions of the session's organization, for its admins: who pays which plan, who is blocked and why, and each
 * subscription's charges and cashback. Privileges DRIVER_SUBSCRIPTION_LIST and DRIVER_SUBSCRIPTION_CHARGE_LIST are enforced at the
 * gateway.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/driver-subscriptions")
@Tag(name = "Driver subscriptions", description = "Drivers' subscriptions and their charges.")
public class DriverSubscriptionAdminController {

    private final DriverSubscriptionUseCase subscriptions;

    public DriverSubscriptionAdminController(DriverSubscriptionUseCase subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Operation(summary = "List drivers' subscriptions", description = "Latest change first; optionally by status (ACTIVE, BLOCKED_DUES, EXPIRED), franchise and driver.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) SubscriptionStatus status,
                                     @RequestParam(required = false) String franchiseId,
                                     @RequestParam(required = false) String driverUserId,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        String tenantId = CallerContext.tenant();
        Paging.Result<DriverSubscription> result = subscriptions.list(tenantId, status, franchiseId, driverUserId, new Paging.Query(page, size));
        List<String> planIds = result.items().stream().map(DriverSubscription::planId).distinct().toList();
        return CommonResponseObject.success(DriverSubscriptionViews.subscriptions(result, subscriptions.plansById(tenantId, planIds)));
    }

    @Operation(summary = "List one subscription's charges", description = "Latest period first, with each charge's cashback. 404 when the subscription is not the organization's.")
    @GetMapping("/{subscriptionId}/charges")
    public CommonResponseObject charges(@PathVariable String subscriptionId, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(PageView.of(subscriptions.charges(CallerContext.tenant(), subscriptionId,
                new Paging.Query(page, size)), ChargeView::of));
    }
}
