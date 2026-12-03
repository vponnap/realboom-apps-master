package com.railcab.config.coverage.domain;

import java.util.Map;

/**
 * A stored coverage run: its index fields plus the collector document exactly as received (after validation).
 *
 * @param summary  index fields
 * @param document the validated collector document (JSON object tree)
 */
public record CoverageRun(CoverageRunSummary summary, Map<String, Object> document) {
}
