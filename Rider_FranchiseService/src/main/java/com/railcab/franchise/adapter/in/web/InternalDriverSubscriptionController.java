package com.railcab.franchise.adapter.in.web;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.DriverSubscriptionViews.StatusView;
import com.railcab.franchise.application.DriverSubscriptionUseCase;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whether a driver may go online (D11), for Rider_DispatchService. Service token only, blocked at the gateway; the organization is a
 * required parameter (never defaulted).
 */
@RestController
@Validated
@RequestMapping(WebConstants.INTERNAL_BASE + "/drivers")
@Tag(name = "Driver subscriptions (internal)", description = "Subscription status of a driver for the go-online check.")
public class InternalDriverSubscriptionController {

    private final DriverSubscriptionUseCase subscriptions;

    public InternalDriverSubscriptionController(DriverSubscriptionUseCase subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Operation(summary = "A driver's subscription status",
            description = "{required, active, validUntil, blockedReason}: required is true when the organization has a subscription plan in force (a driver then needs an active subscription to go online); blockedReason is DUES_LIMIT, PAYMENT_REFUSED, PLAN_UNAVAILABLE, NO_SUBSCRIPTION or EXPIRED when not active.")
    @GetMapping("/{userId}/subscription-status")
    public CommonResponseObject status(@PathVariable @NotBlank @Size(max = 64) String userId,
                                       @RequestParam @NotBlank @Size(max = 64) String tenantId) {
        return CommonResponseObject.success(StatusView.of(subscriptions.status(tenantId.trim(), userId)));
    }
}
