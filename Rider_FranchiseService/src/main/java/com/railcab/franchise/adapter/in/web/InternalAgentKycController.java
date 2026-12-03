package com.railcab.franchise.adapter.in.web;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.AgentKycService;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Service-to-service: where a person's agent KYC stands. Reachable with the shared service token only; not in the gateway's catalogue. */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE)
@Tag(name = "Agent KYC (internal)", description = "Service-to-service lookup of an agent's KYC status.")
public class InternalAgentKycController {

    private final AgentKycService kyc;

    public InternalAgentKycController(AgentKycService kyc) {
        this.kyc = kyc;
    }

    @Operation(summary = "An agent's KYC status", description = "VERIFIED when an identity proof of the person is verified in one of their active agent memberships, PENDING when they have documents but none verified, NONE otherwise.")
    @GetMapping("/agents/{userId}/kyc-status")
    public ResponseEntity<CommonResponseObject> status(@PathVariable String userId, @RequestParam String tenantId) {
        return ResponseEntity.ok(CommonResponseObject.success(Map.of("status", kyc.statusOf(tenantId, userId))));
    }
}
