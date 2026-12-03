package com.matrimonial.api.controller.payment;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.SubscriptionPlanResponse;
import com.matrimonial.api.dto.PurchaseCheckoutResponse;
import com.matrimonial.api.dto.SubscriptionResponse;
import com.matrimonial.api.service.payment.SubscriptionPlanService;
import com.matrimonial.api.service.payment.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionPlanService subscriptionPlanService;
    private final SubscriptionService subscriptionService;
    private final com.matrimonial.api.service.payment.SubscriptionHistoryService subscriptionHistoryService;
    private final com.matrimonial.api.service.identity.SelfRegistrationSettings selfRegistration;

    @GetMapping(ApiPaths.BASE + "/subscription-plans")
    public ResponseEntity<Page<SubscriptionPlanResponse>> listAvailablePlans(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(subscriptionPlanService.listActive(pageable));
    }

    @PostMapping(ApiPaths.BASE + "/subscriptions/purchase/{planId}")
    public ResponseEntity<PurchaseCheckoutResponse> purchase(Authentication authentication, @PathVariable String planId) {
        requireSelfPurchase();
        return ResponseEntity.status(HttpStatus.CREATED).body(subscriptionService.purchase(authentication.getName(), planId));
    }

    @PostMapping(ApiPaths.BASE + "/subscriptions/confirm/{transactionId}")
    public ResponseEntity<SubscriptionResponse> confirm(Authentication authentication, @PathVariable String transactionId) {
        requireSelfPurchase();
        return ResponseEntity.ok(subscriptionService.confirmPurchase(authentication.getName(), transactionId));
    }

    @GetMapping(ApiPaths.BASE + "/subscriptions/me")
    public ResponseEntity<SubscriptionResponse> getMySubscription(Authentication authentication) {
        return subscriptionService.getMyCurrentSubscription(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** The member's own plans with what they used during each. */
    @GetMapping(ApiPaths.BASE + "/subscriptions/history")
    public ResponseEntity<java.util.List<com.matrimonial.api.dto.SubscriptionHistoryResponse>> history(Authentication authentication) {
        return ResponseEntity.ok(subscriptionHistoryService.mine(authentication.getName()));
    }

    @PostMapping(ApiPaths.BASE + "/subscriptions/cancel")
    public ResponseEntity<SubscriptionResponse> cancel(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.cancel(authentication.getName()));
    }

    /** The control behind the view-only plans screen: while plans are assigned by staff, a customer cannot start or confirm a purchase. */
    private void requireSelfPurchase() {
        if (!selfRegistration.selfPurchaseEnabled()) {
            throw new com.matrimonial.api.exception.SelfPurchaseDisabledException();
        }
    }
}
