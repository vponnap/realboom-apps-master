package com.railcab.config.qa.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.qa.application.QaDashboardQuery;
import com.railcab.config.qa.application.QaDashboardService;
import com.railcab.config.qa.domain.QaConstants;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Read side of the QA dashboard (overview, filters, test case table, failures, executions, executive summary) and the
 * delete of one test case. Platform-wide data. Access is decided by the gateway from the CONFIG_QA_* privileges.
 * Common filters: workspace (UI or API, default UI), environment, suite, release, module, subModule, status, q,
 * from and to (dates).
 */
@RestController
@RequestMapping("/api/v1/config/qa")
@Tag(name = "QA dashboard", description = "Quality overview, test cases, failures and summaries of the QA automation runs.")
public class QaDashboardController {

    private static final String CSV_NAME = "qa-test-cases.csv";

    private final QaDashboardService service;

    public QaDashboardController(QaDashboardService service) {
        this.service = service;
    }

    @Operation(summary = "Quality overview",
            description = "KPI tiles, pass/fail per release (newest 12), per-day trend (newest 90 days) and scenario volume. "
                    + "mode=unique (default) counts the latest status of each distinct test case; mode=overall counts every "
                    + "scenario run in the range.")
    @GetMapping("/overview")
    public ResponseEntity<CommonResponseObject> overview(@RequestParam(required = false) String workspace,
                                                         @RequestParam(required = false) String environment,
                                                         @RequestParam(required = false) String suite,
                                                         @RequestParam(required = false) String release,
                                                         @RequestParam(required = false) String from,
                                                         @RequestParam(required = false) String to,
                                                         @RequestParam(required = false) String mode) {
        QaDashboardQuery q = QaDashboardQuery.of(workspace, environment, suite, release, null, null, null, null, from, to);
        return ok(service.overview(q, mode));
    }

    @Operation(summary = "Filter choices", description = "Modules with their sub-modules, environments, the newest 50 releases and the suites.")
    @GetMapping("/filters")
    public ResponseEntity<CommonResponseObject> filters(@RequestParam(required = false) String workspace) {
        return ok(service.filters(workspace));
    }

    @Operation(summary = "List test cases",
            description = "The test case table (Regression and Smoke screens pass suite; the inventory does not). Newest run "
                    + "first; size is capped at 50. totals count the matches by latest status, ignoring the status filter.")
    @GetMapping("/test-cases")
    public ResponseEntity<CommonResponseObject> testCases(@RequestParam(required = false) String workspace,
                                                          @RequestParam(required = false) String environment,
                                                          @RequestParam(required = false) String suite,
                                                          @RequestParam(required = false) String release,
                                                          @RequestParam(required = false) String module,
                                                          @RequestParam(required = false) String subModule,
                                                          @RequestParam(required = false) String status,
                                                          @RequestParam(required = false) String q,
                                                          @RequestParam(required = false) String from,
                                                          @RequestParam(required = false) String to,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(required = false) Integer size) {
        QaDashboardQuery query = QaDashboardQuery.of(workspace, environment, suite, release, module, subModule, status, q,
                from, to);
        return ok(service.testCases(query, page, size == null ? QaConstants.DEFAULT_PAGE_SIZE : size));
    }

    @Operation(summary = "Export test cases", description = "The filtered test case table as CSV, at most 5000 rows.")
    @GetMapping(value = "/test-cases/export", produces = "text/csv")
    public ResponseEntity<String> export(@RequestParam(required = false) String workspace,
                                         @RequestParam(required = false) String environment,
                                         @RequestParam(required = false) String suite,
                                         @RequestParam(required = false) String release,
                                         @RequestParam(required = false) String module,
                                         @RequestParam(required = false) String subModule,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to) {
        QaDashboardQuery query = QaDashboardQuery.of(workspace, environment, suite, release, module, subModule, status, q,
                from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + CSV_NAME + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(QaCsvWriter.testCases(service.exportRows(query)));
    }

    @Operation(summary = "Get one test case", description = "The test case and its newest 20 results.")
    @GetMapping("/test-cases/{id}")
    public ResponseEntity<CommonResponseObject> testCase(@PathVariable String id) {
        return ok(service.testCase(id));
    }

    @Operation(summary = "Forget a test case", description = "Removes the aggregate of one test case; a later run brings it back.")
    @DeleteMapping("/test-cases/{id}")
    public ResponseEntity<CommonResponseObject> deleteTestCase(@PathVariable String id) {
        service.deleteTestCase(id);
        return ResponseEntity.ok(CommonResponseObject.success("QA test case removed", null));
    }

    @Operation(summary = "Failure analysis",
            description = "Failures by category and module, the 20 test cases that fail most, and the 20 flakiest.")
    @GetMapping("/failures")
    public ResponseEntity<CommonResponseObject> failures(@RequestParam(required = false) String workspace,
                                                         @RequestParam(required = false) String environment,
                                                         @RequestParam(required = false) String suite,
                                                         @RequestParam(required = false) String release,
                                                         @RequestParam(required = false) String module,
                                                         @RequestParam(required = false) String subModule,
                                                         @RequestParam(required = false) String from,
                                                         @RequestParam(required = false) String to) {
        return ok(service.failures(QaDashboardQuery.of(workspace, environment, suite, release, module, subModule, null,
                null, from, to)));
    }

    @Operation(summary = "Executions by test set", description = "The newest run of every test set.")
    @GetMapping("/executions/test-sets")
    public ResponseEntity<CommonResponseObject> executions() {
        return ok(service.testSetExecutions());
    }

    @Operation(summary = "Executive summary",
            description = "The one-page summary of a release (the newest unless release is given) compared with the one before.")
    @GetMapping("/executive-summary")
    public ResponseEntity<CommonResponseObject> executiveSummary(@RequestParam(required = false) String workspace,
                                                                 @RequestParam(required = false) String environment,
                                                                 @RequestParam(required = false) String release) {
        return ok(service.executiveSummary(QaDashboardQuery.of(workspace, environment, null, release, null, null, null,
                null, null, null)));
    }

    private static ResponseEntity<CommonResponseObject> ok(Object body) {
        return ResponseEntity.ok(CommonResponseObject.success(body));
    }
}
