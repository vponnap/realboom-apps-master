package com.railcab.config.coverage.domain;

import java.util.List;
import java.util.Map;

/**
 * Computes the summary counts of a document that already passed {@link CoverageDocumentValidator}, using the
 * document's own thresholds. Below floor means the lower of the lines and branches percentages is under the floor;
 * at target means both are at or over the target. Projects with status missing count only as missing.
 */
public final class CoverageSummaryCalculator {

    private CoverageSummaryCalculator() {
    }

    /** The five counts derived from a document. */
    public record Counts(int projectCount, int okCount, int missingCount, int belowFloorCount, int atTargetCount) {
    }

    /**
     * Counts projects by status and threshold position.
     *
     * @param document a validated collector document
     * @return the counts
     */
    public static Counts compute(Map<String, Object> document) {
        Map<?, ?> thresholds = (Map<?, ?>) document.get(CoverageConstants.FIELD_THRESHOLDS);
        double floor = ((Number) thresholds.get(CoverageConstants.FIELD_FLOOR)).doubleValue();
        double target = ((Number) thresholds.get(CoverageConstants.FIELD_TARGET)).doubleValue();
        List<?> projects = (List<?>) document.get(CoverageConstants.FIELD_PROJECTS);
        int ok = 0;
        int missing = 0;
        int below = 0;
        int atTarget = 0;
        for (Object raw : projects) {
            Map<?, ?> project = (Map<?, ?>) raw;
            if (!CoverageConstants.STATUS_OK.equals(project.get(CoverageConstants.FIELD_STATUS))) {
                missing++;
                continue;
            }
            ok++;
            Map<?, ?> metrics = (Map<?, ?>) project.get(CoverageConstants.FIELD_METRICS);
            double lines = pct(metrics.get(CoverageConstants.METRIC_LINES));
            double branches = pct(metrics.get(CoverageConstants.METRIC_BRANCHES));
            if (Math.min(lines, branches) < floor) {
                below++;
            }
            if (lines >= target && branches >= target) {
                atTarget++;
            }
        }
        return new Counts(projects.size(), ok, missing, below, atTarget);
    }

    private static double pct(Object figure) {
        return ((Number) ((Map<?, ?>) figure).get(CoverageConstants.FIELD_PCT)).doubleValue();
    }
}
