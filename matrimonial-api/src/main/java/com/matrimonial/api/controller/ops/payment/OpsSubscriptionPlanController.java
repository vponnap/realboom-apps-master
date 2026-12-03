package com.matrimonial.api.controller.ops.payment;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.CreateSubscriptionPlanRequest;
import com.matrimonial.api.dto.SubscriptionPlanResponse;
import com.matrimonial.api.service.payment.SubscriptionPlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/subscription-plans")
@RequiredArgsConstructor
public class OpsSubscriptionPlanController {

    private final SubscriptionPlanService subscriptionPlanService;
    private final com.matrimonial.api.service.payment.SubscriptionHistoryService subscriptionHistoryService;

    @GetMapping
    public ResponseEntity<Page<SubscriptionPlanResponse>> listAll(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(subscriptionPlanService.listAll(pageable));
    }

    @PostMapping
    public ResponseEntity<SubscriptionPlanResponse> create(@Valid @RequestBody CreateSubscriptionPlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subscriptionPlanService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SubscriptionPlanResponse> update(@PathVariable String id, @Valid @RequestBody CreateSubscriptionPlanRequest request) {
        return ResponseEntity.ok(subscriptionPlanService.update(id, request));
    }

    /** Every member's plans in the caller's organization, newest first. */
    @GetMapping("/subscriptions")
    public ResponseEntity<Page<com.matrimonial.api.dto.SubscriptionHistoryResponse>> subscriptions(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(subscriptionHistoryService.members(pageable));
    }

    @GetMapping("/summary")
    public ResponseEntity<com.matrimonial.api.dto.SubscriptionPlanSummaryResponse> summary() {
        return ResponseEntity.ok(subscriptionPlanService.summary());
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<SubscriptionPlanResponse> activate(@PathVariable String id) {
        return ResponseEntity.ok(subscriptionPlanService.activate(id));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<SubscriptionPlanResponse> deactivate(@PathVariable String id) {
        return ResponseEntity.ok(subscriptionPlanService.deactivate(id));
    }
}
