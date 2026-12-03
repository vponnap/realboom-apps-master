package com.railcab.franchise.adapter.in.web;

import java.time.Instant;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.CustomerAttributionUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.attribution.AttributionSource;
import com.railcab.franchise.domain.attribution.CustomerAttribution;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Service-to-service: who brought a customer in (docs/FRANCHISE_PLAN.md, step 6). Reachable with the shared service token only and
 * blocked at the gateway. The organization is the required {@code X-Tenant-Id} header (a service has no organization of its own);
 * there is no default.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/attributions")
@Tag(name = "Customer attribution (internal)", description = "The franchise, agent and referrer a customer is attributed to.")
public class InternalAttributionController {

    private final CustomerAttributionUseCase attributions;

    public InternalAttributionController(CustomerAttributionUseCase attributions) {
        this.attributions = attributions;
    }

    /** An attribution to record: at least one of {@code franchiseId}, {@code agentUserId} and {@code referrerUserId}. */
    public record AttributionRequest(@NotBlank @Size(max = 100) String applicationCode, @NotBlank @Size(max = 64) String customerUserId,
                                     @Size(max = 64) String franchiseId, @Size(max = 64) String agentUserId,
                                     @Size(max = 64) String referrerUserId, @NotNull AttributionSource source, Instant attributedAt) {
    }

    /** What is stored for the customer, and whether this call changed it. */
    public record AttributionView(String applicationCode, String customerUserId, String franchiseId, String agentUserId,
                                  String referrerUserId, String source, Instant attributedAt, Instant updatedAt, Boolean changed) {

        static AttributionView of(CustomerAttribution a, Boolean changed) {
            return new AttributionView(a.applicationCode(), a.customerUserId(), a.franchiseId(), a.agentUserId(), a.referrerUserId(),
                    a.source().name(), a.attributedAt(), a.updatedAt(), changed);
        }
    }

    @Operation(summary = "Record who brought a customer in",
            description = "Stores the attribution, or fills the fields still empty; a field already set is never moved, so a repeat (or a backfill) is harmless. 400 when it names nobody or a franchise the organization does not have.")
    @PutMapping
    public ResponseEntity<CommonResponseObject> put(@RequestHeader(WebConstants.TENANT_HEADER) String tenantId,
                                                    @Valid @RequestBody AttributionRequest request) {
        var recorded = attributions.record(requireTenant(tenantId), new CustomerAttributionUseCase.Command(request.applicationCode(),
                request.customerUserId(), request.franchiseId(), request.agentUserId(), request.referrerUserId(), request.source(),
                request.attributedAt()));
        return ResponseEntity.ok(CommonResponseObject.success(AttributionView.of(recorded.attribution(), recorded.changed())));
    }

    @Operation(summary = "Who brought a customer in", description = "404 when the customer has no attribution for the application in the organization.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> get(@RequestHeader(WebConstants.TENANT_HEADER) String tenantId,
                                                    @RequestParam String application, @RequestParam String customer) {
        CustomerAttribution found = attributions.find(requireTenant(tenantId), application, customer)
                .orElseThrow(() -> FranchiseException.notFound("No attribution for this customer"));
        return ResponseEntity.ok(CommonResponseObject.success(AttributionView.of(found, null)));
    }

    private static String requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw FranchiseException.invalid(WebConstants.NO_ORGANIZATION);
        }
        return tenantId.trim();
    }
}
