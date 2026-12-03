package com.railcab.config.qa.domain;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;

/** Validates uploads and documents. Pure and stateless; throws {@link QaValidationException} with up to 20 problems. */
public final class QaRunValidator {

    private QaRunValidator() {
    }

    /**
     * Checks a run upload.
     *
     * @param cmd the upload, may be null
     * @throws QaValidationException when any rule is broken
     */
    public static void validate(QaRunCommand cmd) {
        QaProblems p = new QaProblems();
        if (cmd == null) {
            p.add("body: must be a JSON object");
            p.throwIfAny();
            return;
        }
        if (cmd.environment() == null || !QaConstants.ENVIRONMENTS.contains(cmd.environment())) {
            p.add("environment: must be one of " + QaConstants.ENVIRONMENT_LIST);
        }
        text(cmd.tags(), "tags", QaConstants.MAX_TAGS_LENGTH, false, p);
        text(cmd.jenkinsJob(), "jenkinsJob", QaConstants.MAX_JOB_LENGTH, true, p);
        if (cmd.jenkinsBuildNumber() == null || cmd.jenkinsBuildNumber() < 1) {
            p.add("jenkinsBuildNumber: must be a whole number of at least 1");
        }
        if (cmd.jenkinsUrl() != null && cmd.jenkinsUrl().length() > QaConstants.MAX_URL_LENGTH) {
            p.add("jenkinsUrl: at most " + QaConstants.MAX_URL_LENGTH + " characters");
        }
        reportUrl(cmd.reportUrl(), p);
        if (cmd.startedAt() == null) {
            p.add("startedAt: required ISO-8601 timestamp");
        }
        duration(cmd.durationMs(), "durationMs", p);
        if (cmd.documentId() != null && cmd.documentId().length() > QaConstants.MAX_DOCUMENT_ID_LENGTH) {
            p.add("documentId: at most " + QaConstants.MAX_DOCUMENT_ID_LENGTH + " characters");
        }
        checkDashboardFields(cmd, p);
        checkScenarios(cmd.scenarios(), p);
        p.throwIfAny();
    }

    private static void reportUrl(String url, QaProblems p) {
        if (blank(url)) {
            return;
        }
        if (url.length() > QaConstants.MAX_URL_LENGTH) {
            p.add("reportUrl: at most " + QaConstants.MAX_URL_LENGTH + " characters");
        } else if (!QaUrls.isHttpUrl(url)) {
            p.add("reportUrl: must be an http or https address");
        }
    }

    private static void checkDashboardFields(QaRunCommand cmd, QaProblems p) {
        if (!blank(cmd.workspace()) && !QaConstants.WORKSPACES.contains(cmd.workspace())) {
            p.add("workspace: must be UI or API");
        }
        if (!blank(cmd.suite()) && !QaConstants.SUITES.contains(cmd.suite())) {
            p.add("suite: must be REGRESSION, SMOKE or OTHER");
        }
        if (!blank(cmd.release()) && !QaConstants.RELEASE.matcher(cmd.release()).matches()) {
            p.add("release: must be 1 to 64 characters from A-Z 0-9 _");
        }
        text(cmd.testSetId(), "testSetId", QaConstants.MAX_TEST_SET_ID_LENGTH, false, p);
        text(cmd.triggeredBy(), "triggeredBy", QaConstants.MAX_TRIGGERED_BY_LENGTH, false, p);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Checks a document create-or-replace request.
     *
     * @throws QaValidationException when the name, title or markdown is invalid
     */
    public static void validateDocument(String name, String title, String markdown) {
        validateDocument(name, title, markdown, QaConstants.CATEGORY_QA, null);
    }

    /**
     * Checks a document create-or-replace request with its category and module. An API document needs a module and is named
     * {@code api-<module>}.
     *
     * @throws QaValidationException when a field is invalid
     */
    public static void validateDocument(String name, String title, String markdown, String category, String module) {
        QaProblems p = new QaProblems();
        if (category == null || !QaConstants.DOCUMENT_CATEGORIES.contains(category)) {
            p.add("category: must be QA or API");
        }
        boolean api = QaConstants.CATEGORY_API.equals(category);
        if (module != null && !module.isBlank() && (module.length() > QaConstants.MAX_DOCUMENT_MODULE
                || !QaConstants.DOCUMENT_MODULE.matcher(module).matches())) {
            p.add("module: lower-case letters, digits and - starting with a letter, at most " + QaConstants.MAX_DOCUMENT_MODULE
                    + " characters");
        } else if (api && (module == null || module.isBlank())) {
            p.add("module: required for an API document");
        } else if (api && name != null && !name.equals(QaConstants.API_DOCUMENT_PREFIX + module)) {
            p.add("name: an API document is named " + QaConstants.API_DOCUMENT_PREFIX + "<module>");
        }
        if (name == null || !QaConstants.DOCUMENT_NAME.matcher(name).matches()) {
            p.add("name: must be 1 to 64 characters from a-z 0-9 -");
        }
        text(title, "title", QaConstants.MAX_TITLE_LENGTH, true, p);
        if (markdown == null) {
            p.add("markdown: required");
        } else if (markdown.length() > QaConstants.MAX_MARKDOWN_BYTES
                || markdown.getBytes(StandardCharsets.UTF_8).length > QaConstants.MAX_MARKDOWN_BYTES) {
            p.add("markdown: larger than " + QaConstants.MAX_MARKDOWN_BYTES + " bytes");
        }
        p.throwIfAny();
    }

    private static void checkScenarios(List<ScenarioCommand> scenarios, QaProblems p) {
        if (scenarios == null) {
            p.add("scenarios: must be an array");
            return;
        }
        if (scenarios.size() > QaConstants.MAX_SCENARIOS) {
            p.add("scenarios: at most " + QaConstants.MAX_SCENARIOS + " entries");
            return;
        }
        for (int i = 0; i < scenarios.size() && !p.full(); i++) {
            checkScenario(scenarios.get(i), "scenarios[" + i + "]", p);
        }
        long evidence = scenarios.stream().filter(s -> s != null && s.evidence() != null).mapToLong(s -> s.evidence().size()).sum();
        if (evidence > QaConstants.MAX_EVIDENCE_PER_RUN) {
            p.add("scenarios: at most " + QaConstants.MAX_EVIDENCE_PER_RUN + " evidence entries in one run");
        }
    }

    private static void checkScenario(ScenarioCommand s, String path, QaProblems p) {
        if (s == null) {
            p.add(path + ": must be an object");
            return;
        }
        text(s.feature(), path + ".feature", QaConstants.MAX_FEATURE_LENGTH, true, p);
        text(s.name(), path + ".name", QaConstants.MAX_SCENARIO_NAME_LENGTH, true, p);
        if (s.pilotId() != null && s.pilotId().length() > QaConstants.MAX_PILOT_ID_LENGTH) {
            p.add(path + ".pilotId: at most " + QaConstants.MAX_PILOT_ID_LENGTH + " characters");
        }
        if (!blank(s.tcId()) && !QaConstants.TC_ID.matcher(s.tcId()).matches()) {
            p.add(path + ".tcId: must look like ROU_RW_036");
        }
        text(s.testKey(), path + ".testKey", QaConstants.MAX_TEST_KEY_LENGTH, false, p);
        text(s.app(), path + ".app", QaConstants.MAX_APP_LENGTH, false, p);
        text(s.module(), path + ".module", QaConstants.MAX_MODULE_LENGTH, false, p);
        text(s.subModule(), path + ".subModule", QaConstants.MAX_SUB_MODULE_LENGTH, false, p);
        checkEndpoints(s.endpoints(), path + ".endpoints", p);
        checkEvidence(s.evidence(), path + ".evidence", p);
        if (s.status() == null || !QaConstants.SCENARIO_STATUSES.contains(s.status())) {
            p.add(path + ".status: must be PASSED, FAILED or SKIPPED");
        }
        duration(s.durationMs(), path + ".durationMs", p);
        if (s.tags() != null) {
            if (s.tags().size() > QaConstants.MAX_SCENARIO_TAGS) {
                p.add(path + ".tags: at most " + QaConstants.MAX_SCENARIO_TAGS + " entries");
            } else if (s.tags().stream().anyMatch(t -> t == null || t.length() > QaConstants.MAX_SCENARIO_TAG_LENGTH)) {
                p.add(path + ".tags: each tag must be at most " + QaConstants.MAX_SCENARIO_TAG_LENGTH + " characters");
            }
        }
    }

    private static void checkEvidence(List<QaEvidence> evidence, String path, QaProblems p) {
        if (evidence == null) {
            return;
        }
        if (evidence.size() > QaConstants.MAX_EVIDENCE_PER_SCENARIO) {
            p.add(path + ": at most " + QaConstants.MAX_EVIDENCE_PER_SCENARIO + " entries");
            return;
        }
        for (int i = 0; i < evidence.size() && !p.full(); i++) {
            QaEvidence e = evidence.get(i);
            String at = path + "[" + i + "]";
            if (e == null) {
                p.add(at + ": must be an object");
                continue;
            }
            if (e.documentId() == null || !QaConstants.EVIDENCE_DOCUMENT_ID.matcher(e.documentId()).matches()) {
                p.add(at + ".documentId: 1 to 100 characters from A-Z a-z 0-9 -");
            }
            if (e.kind() == null || !QaConstants.EVIDENCE_KINDS.contains(e.kind())) {
                p.add(at + ".kind: must be SCREEN or FAILURE");
            }
            if (e.name() != null && e.name().length() > QaConstants.MAX_EVIDENCE_NAME) {
                p.add(at + ".name: at most " + QaConstants.MAX_EVIDENCE_NAME + " characters");
            }
        }
    }

    private static void checkEndpoints(List<QaEndpointHit> hits, String path, QaProblems p) {
        if (hits == null) {
            return;
        }
        if (hits.size() > QaConstants.MAX_ENDPOINTS_PER_SCENARIO) {
            p.add(path + ": at most " + QaConstants.MAX_ENDPOINTS_PER_SCENARIO + " entries");
            return;
        }
        for (int i = 0; i < hits.size() && !p.full(); i++) {
            QaEndpointHit h = hits.get(i);
            String at = path + "[" + i + "]";
            if (h == null) {
                p.add(at + ": must be an object");
                continue;
            }
            if (h.method() == null || !QaConstants.HTTP_METHODS.contains(h.method().toUpperCase(java.util.Locale.ROOT))) {
                p.add(at + ".method: must be one of " + String.join(", ", QaConstants.METHOD_ORDER));
            }
            if (h.path() == null || !h.path().startsWith("/") || h.path().length() > QaConstants.MAX_ENDPOINT_PATH
                    || h.path().chars().anyMatch(Character::isWhitespace)) {
                p.add(at + ".path: must start with / and be at most " + QaConstants.MAX_ENDPOINT_PATH + " characters without spaces");
            }
            if (h.count() != null && (h.count() < 1 || h.count() > QaConstants.MAX_ENDPOINT_CALLS)) {
                p.add(at + ".count: must be between 1 and " + QaConstants.MAX_ENDPOINT_CALLS);
            }
            if (h.statuses() != null && (h.statuses().size() > QaConstants.MAX_ENDPOINT_STATUSES
                    || h.statuses().stream().anyMatch(st -> st == null || st < 100 || st > 599))) {
                p.add(at + ".status: at most " + QaConstants.MAX_ENDPOINT_STATUSES + " HTTP statuses between 100 and 599");
            }
        }
    }

    private static void duration(Long value, String path, QaProblems p) {
        if (value == null || value < 0) {
            p.add(path + ": must be a non-negative whole number");
        }
    }

    private static void text(String value, String path, int max, boolean required, QaProblems p) {
        if (value == null || value.isBlank()) {
            if (required) {
                p.add(path + ": required");
            }
        } else if (value.length() > max) {
            p.add(path + ": at most " + max + " characters");
        }
    }
}
