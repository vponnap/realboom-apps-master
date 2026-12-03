package com.railcab.franchise.domain.onboarding;

/** An administrator's decision on a KYC document or the bank account, and the status it leads to. */
public enum ReviewDecision {
    VERIFY(ReviewStatus.VERIFIED),
    REJECT(ReviewStatus.REJECTED);

    private final ReviewStatus result;

    ReviewDecision(ReviewStatus result) {
        this.result = result;
    }

    /** The status the reviewed item gets. */
    public ReviewStatus result() {
        return result;
    }
}
