package com.railcab.config.coverage.domain;

import java.time.Instant;

/**
 * Index fields of one stored coverage run (everything except the document). Coverage data is platform-wide: there
 * is deliberately no tenant id.
 *
 * @param runId           generated UUID
 * @param createdAt       server time of the upload
 * @param uploadedBy      user id from the token
 * @param gitBranch       branch recorded by the collector, may be null
 * @param gitCommit       short commit recorded by the collector, may be null
 * @param projectCount    projects in the document
 * @param okCount         projects with status ok
 * @param missingCount    projects with status missing
 * @param belowFloorCount ok projects whose lowest of lines and branches is under the floor
 * @param atTargetCount   ok projects whose lines and branches are both at or over the target
 */
public record CoverageRunSummary(String runId, Instant createdAt, String uploadedBy, String gitBranch, String gitCommit,
                                 int projectCount, int okCount, int missingCount, int belowFloorCount,
                                 int atTargetCount) {
}
