package com.railcab.franchise.domain.onboarding;

/** A validated review decision; {@code reason} is set only for a rejection. */
public record Review(ReviewDecision decision, String reason) {

    /** The status the reviewed item gets. */
    public ReviewStatus result() {
        return decision.result();
    }
}
