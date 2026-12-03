package com.rider.workflowservice.allocation;

import java.util.Locale;

/** How a step that is offered to several people is handed to one of them when it opens. */
public enum AllocationStrategy {
    /** Nobody is picked: everyone offered the step sees it and one of them claims it. */
    POOL,
    /** Each new step goes to the next person in turn, wrapping round, whatever they are already holding. */
    ROUND_ROBIN,
    /** Each new step goes to whoever holds the fewest open steps; ties are shared out in turn. */
    LEAST_LOADED;

    /** The strategy named by {@code text} (any case), or {@code fallback} when it is blank or not a strategy. */
    public static AllocationStrategy parse(String text, AllocationStrategy fallback) {
        if (text == null || text.isBlank()) {
            return fallback;
        }
        try {
            return valueOf(text.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
