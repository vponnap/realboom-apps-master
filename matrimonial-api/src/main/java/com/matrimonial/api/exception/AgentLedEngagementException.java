package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * The customer's organization runs through agents, so this action (messaging, or changing personal details) is done by their
 * agent, not by the customer. The code lets the apps show the right message instead of a generic failure.
 */
public class AgentLedEngagementException extends ApiException {
    public AgentLedEngagementException() {
        super(HttpStatus.FORBIDDEN, "AGENT_LED_ENGAGEMENT", "Your agent handles this for you. Please contact your agent");
    }
}
