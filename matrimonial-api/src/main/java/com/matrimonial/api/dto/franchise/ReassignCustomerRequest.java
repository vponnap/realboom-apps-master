package com.matrimonial.api.dto.franchise;

import jakarta.validation.constraints.Size;

/** Moves a customer, or all of an agent's customers, to {@code agentUserId}; null puts them in the franchise pool. */
public record ReassignCustomerRequest(@Size(max = 255) String agentUserId, @Size(max = 100) String reason) {
}
