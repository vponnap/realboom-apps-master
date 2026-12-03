package com.railcab.config.qa.domain;

/**
 * Test cases by latest status.
 *
 * @param passed  passed
 * @param failed  failed
 * @param skipped skipped
 */
public record QaStatusCounts(long passed, long failed, long skipped) {

    /** All three. */
    public long total() {
        return passed + failed + skipped;
    }
}
