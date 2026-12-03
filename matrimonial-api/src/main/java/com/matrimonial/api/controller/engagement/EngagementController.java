package com.matrimonial.api.controller.engagement;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.engagement.AgentRequestCreateRequest;
import com.matrimonial.api.dto.engagement.AgentRequestResponse;
import com.matrimonial.api.dto.engagement.EngagementPolicyResponse;
import com.matrimonial.api.service.engagement.AgentRequestService;
import com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer-facing side of the operating model: what the signed-in customer may do themselves, and the "ask my agent" requests
 * that replace direct interests in agent-led organizations. Self-service for the signed-in customer, so no catalogue privilege;
 * the customer is always the token's user.
 */
@RestController
@RequiredArgsConstructor
public class EngagementController {

    private final MatrimonyEngagementPolicyResolver policies;
    private final AgentRequestService agentRequests;

    /** What the caller may do themselves; the apps hide the rest. */
    @GetMapping(ApiPaths.BASE + "/engagement-policy")
    public ResponseEntity<EngagementPolicyResponse> policy(Authentication authentication) {
        return ResponseEntity.ok(EngagementPolicyResponse.of(policies.forUser(authentication.getName())));
    }

    /** Asks the caller's agent to pursue a profile. */
    @PostMapping(ApiPaths.BASE + "/agent-requests")
    public ResponseEntity<AgentRequestResponse> request(Authentication authentication, @Valid @RequestBody AgentRequestCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(agentRequests.request(authentication.getName(), request.profileId()));
    }

    /** The caller's own requests, newest first. */
    @GetMapping(ApiPaths.BASE + "/agent-requests")
    public ResponseEntity<List<AgentRequestResponse>> mine(Authentication authentication) {
        return ResponseEntity.ok(agentRequests.mine(authentication.getName()));
    }

    /** The caller's latest request about one profile; 204 when none. */
    @GetMapping(ApiPaths.BASE + "/agent-requests/with/{profileId}")
    public ResponseEntity<AgentRequestResponse> with(Authentication authentication, @PathVariable String profileId) {
        return agentRequests.with(authentication.getName(), profileId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
