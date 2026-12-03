package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What staff do with a complaint: resolve it (a resolution is required) or pass it on to HQ. */
public record ComplaintActionRequest(@NotNull Action action, @Size(max = 1000) String resolution) {

    public enum Action {
        RESOLVE,
        ESCALATE
    }
}
