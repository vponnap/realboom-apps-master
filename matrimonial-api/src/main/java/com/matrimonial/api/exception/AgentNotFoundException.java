package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class AgentNotFoundException extends ApiException {
    public AgentNotFoundException() {
        super(HttpStatus.NOT_FOUND, "AGENT_NOT_FOUND", "Agent not found");
    }
}
