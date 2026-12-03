package com.matrimonial.api.controller.franchise;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.CustomerAgentAssignment;
import com.matrimonial.api.dto.franchise.CustomerAgentAssignmentResponse;
import com.matrimonial.api.dto.franchise.ReassignCustomerRequest;
import com.matrimonial.api.dto.franchise.ReassignedCustomersResponse;
import com.matrimonial.api.service.agent.CustomerAssignmentService;
import com.matrimonial.api.service.identity.CallerTenant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Moves customers between agents, for example when an agent leaves. The organization comes from the token, and a franchise person
 * only reaches customers of their own franchises. Which privilege allows each call is in the gateway's catalogue.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/franchise")
@RequiredArgsConstructor
public class CustomerAssignmentController {

    private final CustomerAssignmentService assignmentService;

    /** Changes the managing agent of one customer; a null agent puts the customer in the franchise pool. */
    @PutMapping("/customers/{userId}/agent")
    public ResponseEntity<CustomerAgentAssignmentResponse> reassignCustomer(Authentication authentication, @PathVariable String userId,
                                                                            @Valid @RequestBody ReassignCustomerRequest request) {
        CustomerAgentAssignment moved = assignmentService.reassignCustomer(CallerTenant.of(authentication),
                authentication.getName(), userId, request.agentUserId(), request.reason());
        return ResponseEntity.ok(new CustomerAgentAssignmentResponse(moved.getCustomerUserId(), moved.getAgentUserId(),
                moved.getFranchiseId(), moved.getPreviousAgentUserId(), moved.getAssignedAt(), moved.getReason()));
    }

    /** Moves all of an agent's customers (that the caller may reach) to another agent, or to the pool when the target is null. */
    @PostMapping("/agents/{agentUserId}/reassign-customers")
    public ResponseEntity<ReassignedCustomersResponse> reassignAgentCustomers(Authentication authentication,
                                                                              @PathVariable String agentUserId,
                                                                              @Valid @RequestBody ReassignCustomerRequest request) {
        int moved = assignmentService.reassignAgentCustomers(CallerTenant.of(authentication), authentication.getName(),
                agentUserId, request.agentUserId(), request.reason());
        return ResponseEntity.ok(new ReassignedCustomersResponse(moved));
    }
}
