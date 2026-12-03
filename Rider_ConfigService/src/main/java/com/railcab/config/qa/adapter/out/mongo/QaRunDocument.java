package com.railcab.config.qa.adapter.out.mongo;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/**
 * MongoDB form of a QA run (collection {@code config_qa_run}). Platform-wide: no tenant field. The unique index is
 * the idempotency key (one Jenkins build publishes one run per workspace); the others serve the newest-first lists.
 * Documents stored before the dashboard have no release, suite or workspace: the adapter reads them as LEGACY, OTHER
 * and API.
 */
@Document(collection = "config_qa_run")
@CompoundIndex(name = "ux_qa_run_build_ws",
        def = "{'environment': 1, 'jenkinsJob': 1, 'jenkinsBuildNumber': 1, 'workspace': 1}", unique = true)
@CompoundIndex(name = "ix_qa_run_started", def = "{'startedAt': -1, '_id': 1}")
@CompoundIndex(name = "ix_qa_run_env_started", def = "{'environment': 1, 'startedAt': -1, '_id': 1}")
@CompoundIndex(name = "ix_qa_run_ws_started", def = "{'workspace': 1, 'startedAt': -1, '_id': 1}")
@CompoundIndex(name = "ix_qa_run_release", def = "{'release': 1, 'workspace': 1}")
@CompoundIndex(name = "ix_qa_run_test_set", def = "{'testSetId': 1, 'startedAt': -1}")
@Getter
@Setter
public class QaRunDocument {

    @Id
    private String id;
    private String environment;
    private String tags;
    private String status;
    private int total;
    private int passed;
    private int failed;
    private int skipped;
    private long durationMs;
    private Instant startedAt;
    private String jenkinsJob;
    private int jenkinsBuildNumber;
    private String jenkinsUrl;
    private String documentId;
    private Instant createdAt;
    private String release;
    private String suite;
    private String workspace;
    private String testSetId;
    private String triggeredBy;
    private String reportUrl;
    private List<Map<String, Object>> scenarios;
}
