package com.railcab.config.coverage.adapter.out.mongo;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/**
 * MongoDB form of a coverage run (collection {@code config_coverage_run}); the id is the run id. Platform-wide data:
 * no tenant field. The compound index serves the newest-first list and the retention pass.
 */
@Document(collection = "config_coverage_run")
@CompoundIndex(name = "ix_coverage_run_created", def = "{'createdAt': -1, '_id': 1}")
@Getter
@Setter
public class CoverageRunDocument {

    @Id
    private String runId;
    private Instant createdAt;
    private String uploadedBy;
    private String gitBranch;
    private String gitCommit;
    private int projectCount;
    private int okCount;
    private int missingCount;
    private int belowFloorCount;
    private int atTargetCount;
    private Map<String, Object> document;
}
