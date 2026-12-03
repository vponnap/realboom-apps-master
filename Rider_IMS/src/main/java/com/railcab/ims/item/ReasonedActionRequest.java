package com.railcab.ims.item;

/** Shared body shape for lifecycle actions that take an optional/mandatory reason (reject, discontinue, reinstate). */
public record ReasonedActionRequest(String reason, boolean override) {
}
