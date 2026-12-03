package com.railcab.config.qa.domain;

import java.util.List;

/** Derives the counts and the status of a run from its scenarios. */
public final class QaRunCalculator {

    private QaRunCalculator() {
    }

    /**
     * Counts and status of a run.
     *
     * @param total   scenarios
     * @param passed  passed
     * @param failed  failed
     * @param skipped skipped
     * @param status  PASSED, FAILED or UNSTABLE
     */
    public record Result(int total, int passed, int failed, int skipped, String status) {
    }

    /**
     * Status rule: FAILED if any scenario failed; else UNSTABLE if some were skipped and none passed; else PASSED.
     *
     * @param scenarios validated scenarios
     * @return the counts and status
     */
    public static Result compute(List<QaScenario> scenarios) {
        int passed = 0;
        int failed = 0;
        int skipped = 0;
        for (QaScenario s : scenarios) {
            switch (s.status()) {
                case QaConstants.STATUS_PASSED -> passed++;
                case QaConstants.STATUS_FAILED -> failed++;
                default -> skipped++;
            }
        }
        String status = failed > 0 ? QaConstants.STATUS_FAILED
                : skipped > 0 && passed == 0 ? QaConstants.STATUS_UNSTABLE : QaConstants.STATUS_PASSED;
        return new Result(scenarios.size(), passed, failed, skipped, status);
    }
}
