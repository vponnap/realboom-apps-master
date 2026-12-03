package com.railcab.config.qa.adapter.in.web;

import java.util.List;
import java.util.stream.Collectors;

import com.railcab.config.qa.application.QaDashboardModels.TestCaseRow;

/**
 * Writes the test case table as CSV. Every cell is quoted, quotes are doubled, and a cell that starts with {@code =},
 * {@code +}, {@code -}, {@code @}, a tab or a carriage return gets a leading apostrophe so a spreadsheet never runs it as
 * a formula (failure messages come from test output).
 */
final class QaCsvWriter {

    private static final String HEADER = "tcId,testKey,name,module,subModule,environment,suites,status,iteration,passCount,"
            + "failCount,skipCount,durationMs,lastRunAt,release,reportUrl,failureCategory,failureMessage";

    private QaCsvWriter() {
    }

    static String testCases(List<TestCaseRow> rows) {
        StringBuilder out = new StringBuilder(HEADER).append("\r\n");
        for (TestCaseRow r : rows) {
            out.append(String.join(",", cell(r.tcId()), cell(r.testKey()), cell(r.name()), cell(r.module()),
                    cell(r.subModule()), cell(r.environment()), cell(r.suites().stream().collect(Collectors.joining(" "))),
                    cell(r.status()), cell(r.iteration()), cell(r.passCount()), cell(r.failCount()), cell(r.skipCount()),
                    cell(r.durationMs()), cell(r.lastRunAt()), cell(r.release()), cell(r.reportUrl()), cell(r.failureCategory()),
                    cell(r.failureMessage()))).append("\r\n");
        }
        return out.toString();
    }

    private static final String ENDPOINT_HEADER = "method,path,privilegeName,module,subModule,documented,hitCount,callCount,"
            + "lastHitAt,mappedTestKeys";

    static String endpoints(List<com.railcab.config.qa.application.QaEndpointModels.Item> rows) {
        StringBuilder out = new StringBuilder(ENDPOINT_HEADER).append("\r\n");
        for (var r : rows) {
            out.append(String.join(",", cell(r.method()), cell(r.path()), cell(r.privilegeName()), cell(r.module()),
                    cell(r.subModule()), cell(r.documented()), cell(r.hitCount()), cell(r.callCount()), cell(r.lastHitAt()),
                    cell(String.join(";", r.mappedTestKeys())))).append("\r\n");
        }
        return out.toString();
    }

    static String cell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
