package com.railcab.config.qa.adapter.in.web;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.config.qa.domain.QaCatalogEntry;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaEndpointHit;
import com.railcab.config.qa.domain.QaEvidence;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaTestSet;

/** Request and response shapes of the QA automation API. */
public final class QaDtos {

    private QaDtos() {
    }

    /** One scenario in an upload. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScenarioRequest(String feature, String name, List<String> tags, String pilotId, String status,
                                  Long durationMs, String failureMessage, String tcId, String testKey, String app,
                                  String module, String subModule, List<EndpointRequest> endpoints,
                                  List<EvidenceRequest> evidence) {
        QaRunCommand.ScenarioCommand toCommand() {
            return new QaRunCommand.ScenarioCommand(feature, name, tags, pilotId, status, durationMs, failureMessage,
                    tcId, testKey, app, module, subModule, endpoints == null ? null
                            : endpoints.stream().map(e -> e == null ? null : e.toHit()).toList(),
                    evidence == null ? null : evidence.stream().map(e -> e == null ? null : e.toEvidence()).toList());
        }
    }

    /** A screenshot of a scenario, already stored as a document. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EvidenceRequest(String documentId, String kind, String name) {
        QaEvidence toEvidence() {
            return new QaEvidence(documentId, kind, name);
        }
    }

    /** Calls a scenario made to one API endpoint. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EndpointRequest(String method, String path, Integer count, List<Integer> status) {
        QaEndpointHit toHit() {
            return new QaEndpointHit(method, path, count, status);
        }
    }

    /** One entry of the gateway privilege catalog. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CatalogEntryRequest(Integer privilegeId, String privilegeName, List<String> method, String path, String service,
                                      String module, String subModule, String operation, String description) {
        QaCatalogEntry toEntry() {
            return new QaCatalogEntry(privilegeId, privilegeName, method, path, service, module, subModule, operation,
                    description);
        }
    }

    /** The whole catalog, sent on every publish. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SyncRequest(String source, List<CatalogEntryRequest> entries) {
    }

    /** The upload of one run; counts and status are derived by the server. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CreateRunRequest(String environment, String tags, String jenkinsJob, Integer jenkinsBuildNumber,
                                   String jenkinsUrl, Instant startedAt, Long durationMs, String documentId,
                                   String release, String suite, String workspace, String testSetId,
                                   String triggeredBy, String reportUrl, List<ScenarioRequest> scenarios) {
        QaRunCommand toCommand() {
            return new QaRunCommand(environment, tags, jenkinsJob, jenkinsBuildNumber, jenkinsUrl, startedAt,
                    durationMs, documentId, release, suite, workspace, testSetId, triggeredBy, reportUrl, scenarios == null ? null
                            : scenarios.stream().map(s -> s == null ? null : s.toCommand()).toList());
        }
    }

    /** Create-or-replace of a document. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DocumentRequest(String name, String title, String markdown, String category, String module) {
    }

    /** Create or change of a test set; {@code version} is required on change. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TestSetRequest(String name, String workspace, String suite, String tagExpression, String description,
                                 Long version) {
    }

    /** Start a run of a test set. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RunTestSetRequest(String environment) {
    }

    /** Start a run of any tag expression. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TriggerRequest(String workspace, String suite, String environment, String tagExpression) {
    }

    /** One run in the list, and the top of the detail. */
    public record RunSummaryResponse(String id, String environment, String tags, String status, int total, int passed,
                                     int failed, int skipped, long durationMs, Instant startedAt, String jenkinsJob,
                                     int jenkinsBuildNumber, String jenkinsUrl, String documentId, Instant createdAt,
                                     String release, String suite, String workspace, String testSetId,
                                     String triggeredBy, String reportUrl) {
        static RunSummaryResponse of(QaRunSummary s) {
            return new RunSummaryResponse(s.id(), s.environment(), s.tags(), s.status(), s.total(), s.passed(),
                    s.failed(), s.skipped(), s.durationMs(), s.startedAt(), s.jenkinsJob(), s.jenkinsBuildNumber(),
                    s.jenkinsUrl(), s.documentId(), s.createdAt(), s.release(), s.suite(), s.workspace(),
                    s.testSetId(), s.triggeredBy(), s.reportUrl());
        }
    }

    /** One scenario of a run. */
    public record ScenarioResponse(String feature, String name, List<String> tags, String pilotId, String status,
                                   long durationMs, String failureMessage, String tcId, String testKey, String app,
                                   String module, String subModule, List<QaEvidence> evidence) {
        static ScenarioResponse of(QaScenario s) {
            return new ScenarioResponse(s.feature(), s.name(), s.tags(), s.pilotId(), s.status(), s.durationMs(),
                    s.failureMessage(), s.tcId(), s.testKey(), s.app(), s.module(), s.subModule(), s.evidence());
        }
    }

    /** One run with its scenarios. */
    public record RunDetailResponse(String id, String environment, String tags, String status, int total, int passed,
                                    int failed, int skipped, long durationMs, Instant startedAt, String jenkinsJob,
                                    int jenkinsBuildNumber, String jenkinsUrl, String documentId, Instant createdAt,
                                    String release, String suite, String workspace, String testSetId,
                                    String triggeredBy, String reportUrl, List<ScenarioResponse> scenarios) {
        static RunDetailResponse of(QaRun run) {
            QaRunSummary s = run.summary();
            return new RunDetailResponse(s.id(), s.environment(), s.tags(), s.status(), s.total(), s.passed(),
                    s.failed(), s.skipped(), s.durationMs(), s.startedAt(), s.jenkinsJob(), s.jenkinsBuildNumber(),
                    s.jenkinsUrl(), s.documentId(), s.createdAt(), s.release(), s.suite(), s.workspace(),
                    s.testSetId(), s.triggeredBy(), s.reportUrl(), run.scenarios().stream().map(ScenarioResponse::of).toList());
        }
    }

    /** One test set. */
    public record TestSetResponse(String id, String name, String workspace, String suite, String tagExpression,
                                  String description, String createdBy, Instant createdAt, Instant updatedAt,
                                  Long version) {
        static TestSetResponse of(QaTestSet t) {
            return new TestSetResponse(t.id(), t.name(), t.workspace(), t.suite(), t.tagExpression(), t.description(),
                    t.createdBy(), t.createdAt(), t.updatedAt(), t.version());
        }
    }

    /** A document in the list. */
    public record DocumentInfoResponse(String name, String title, Instant updatedAt, int sizeBytes, String category, String module) {
        static DocumentInfoResponse of(QaDocumentInfo i) {
            return new DocumentInfoResponse(i.name(), i.title(), i.updatedAt(), i.sizeBytes(), i.category(), i.module());
        }
    }

    /** One document with its markdown. */
    public record DocumentResponse(String name, String title, String markdown, Instant updatedAt, String category, String module) {
        static DocumentResponse of(QaDocument d) {
            return new DocumentResponse(d.name(), d.title(), d.markdown(), d.updatedAt(), d.category(), d.module());
        }
    }
}
