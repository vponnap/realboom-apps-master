package com.railcab.franchise.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.SaleOperatorUseCase;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Service-to-service: which franchise operates a sale in a place. Reachable with the shared {@code X-Rider-Service-Token}
 * only, never with an end-user token, and not in the gateway's privilege catalogue. The organization is named by the caller
 * (the tenant of the sale's booking token), since a service has no organization of its own.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE)
@Tag(name = "Sale operator (internal)", description = "Which franchise covers a sale's place.")
public class InternalOperatorController {

    private final SaleOperatorUseCase operators;

    public InternalOperatorController(SaleOperatorUseCase operators) {
        this.operators = operators;
    }

    /** The answer: {@code covered} false when no franchise covers the place (the booking service then refuses the sale there). */
    public record OperatorRef(boolean covered, String franchiseId, String code, String heldLocationId) {
    }

    @Operation(summary = "The franchise covering a place",
            description = "The ACTIVE, onboarded franchise of the organization holding the place, or the nearest place above it, for the "
                    + "application. With lat and lng (the pickup point) the most specific place containing the point is tried first "
                    + "(a ward inside the city), then locationId (the city) as the fallback; give locationId, the point, or both. "
                    + "Not covered (still 200) when none does or the place is unknown or switched off. Idempotent read.")
    @GetMapping("/operator")
    public ResponseEntity<CommonResponseObject> operator(@RequestParam String tenantId, @RequestParam String applicationCode,
                                                         @RequestParam(required = false) String locationId,
                                                         @RequestParam(required = false) Double lat,
                                                         @RequestParam(required = false) Double lng) {
        OperatorRef ref = operators.operatorOf(tenantId, applicationCode, locationId, lat, lng)
                .map(f -> new OperatorRef(true, f.franchiseId(), f.code(), f.heldLocationId()))
                .orElseGet(() -> new OperatorRef(false, null, null, null));
        return ResponseEntity.ok(CommonResponseObject.success(ref));
    }
}
