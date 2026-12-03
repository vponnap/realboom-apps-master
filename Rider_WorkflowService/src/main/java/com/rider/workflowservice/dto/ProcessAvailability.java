package com.rider.workflowservice.dto;

/** Answer of the internal process lookup. */
public record ProcessAvailability(String processKey, boolean exists) {
}
