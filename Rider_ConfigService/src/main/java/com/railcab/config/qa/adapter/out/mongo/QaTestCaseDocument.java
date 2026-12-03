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
 * MongoDB form of a test case aggregate (collection {@code config_qa_test_case}). Platform-wide: no tenant field. The
 * unique index is the aggregate's key; the others serve the filters of the dashboard tables.
 */
@Document(collection = "config_qa_test_case")
@CompoundIndex(name = "ux_qa_test_case_key", def = "{'workspace': 1, 'environment': 1, 'testKey': 1}", unique = true)
@CompoundIndex(name = "ix_qa_test_case_module", def = "{'workspace': 1, 'module': 1, 'subModule': 1}")
@CompoundIndex(name = "ix_qa_test_case_status", def = "{'workspace': 1, 'latestStatus': 1}")
@CompoundIndex(name = "ix_qa_test_case_last_run", def = "{'workspace': 1, 'lastRunAt': -1, '_id': 1}")
@CompoundIndex(name = "ix_qa_test_case_release", def = "{'workspace': 1, 'lastRelease': 1}")
@Getter
@Setter
public class QaTestCaseDocument {

    @Id
    private String id;
    private String workspace;
    private String environment;
    private String tcId;
    private String testKey;
    private String name;
    private String app;
    private String module;
    private String subModule;
    private List<String> suites;
    private String latestStatus;
    private int runCount;
    private int passCount;
    private int failCount;
    private int skipCount;
    private long lastDurationMs;
    private Instant lastRunAt;
    private String lastRunId;
    private String lastRelease;
    private String lastReportUrl;
    private String lastFailureMessage;
    private String failureCategory;
    private Instant firstSeenAt;
    private List<Map<String, Object>> history;
}
