package com.rider.workflowservice.changerequest;

/**
 * Body of approve / reject. The comment is optional when approving and required when rejecting.
 *
 * @param comment the checker's note
 */
public record DecisionRequest(String comment) {
}
