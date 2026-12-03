package com.railcab.config.qa.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaDashboardModels.TestCaseRow;

/** The CSV of the test case table: quoting and protection against spreadsheet formulas. */
class QaCsvWriterTest {

    private static TestCaseRow row(String name, String message) {
        return new TestCaseRow("id-1", "ROU_RW_001", "riderweb:today.overview", name, "riderweb", "platform", "today.overview", "qa",
                List.of("REGRESSION", "SMOKE"), "FAILED", 3, 1, 2, 0, 1500, Instant.parse("2026-10-26T08:00:00Z"), "run-1",
                "QA_REG_OCT26_R1", "https://reports.example/allure/1/", "ASSERTION", message);
    }

    @Test
    void theHeaderIsFollowedByOneLinePerRow() {
        String csv = QaCsvWriter.testCases(List.of(row("Today opens", "expected 200")));
        String[] lines = csv.split("\r\n");
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).startsWith("tcId,testKey,name,module,subModule,environment,suites,status,iteration");
        assertThat(lines[1]).isEqualTo("\"ROU_RW_001\",\"riderweb:today.overview\",\"Today opens\",\"platform\",\"today.overview\",\"qa\","
                + "\"REGRESSION SMOKE\",\"FAILED\",\"3\",\"1\",\"2\",\"0\",\"1500\",\"2026-10-26T08:00:00Z\",\"QA_REG_OCT26_R1\",\"https://reports.example/allure/1/\","
                + "\"ASSERTION\",\"expected 200\"");
    }

    @Test
    void anEmptyTableIsJustTheHeader() {
        assertThat(QaCsvWriter.testCases(List.of()).split("\r\n")).hasSize(1);
    }

    @Test
    void quotesAreDoubledAndNewlinesStayInsideTheCell() {
        assertThat(QaCsvWriter.cell("say \"hi\"\nthere")).isEqualTo("\"say \"\"hi\"\"\nthere\"");
        assertThat(QaCsvWriter.cell(null)).isEqualTo("\"\"");
        assertThat(QaCsvWriter.cell(42)).isEqualTo("\"42\"");
    }

    @Test
    void aCellThatCouldRunAsAFormulaGetsALeadingApostrophe() {
        for (String dangerous : new String[] {"=SUM(A1)", "+1", "-2", "@cmd", "\tx", "\rx"}) {
            assertThat(QaCsvWriter.cell(dangerous)).startsWith("\"'");
        }
        assertThat(QaCsvWriter.cell("a=b")).isEqualTo("\"a=b\"");
        assertThat(QaCsvWriter.testCases(List.of(row("=HYPERLINK(\"http://x\")", "-1")))).contains("\"'=HYPERLINK(\"\"http://x\"\")\"")
                .contains("\"'-1\"");
    }

    @Test
    void theEndpointTableIsAlsoCsvWithTheSameProtection() {
        var rows = List.of(new com.railcab.config.qa.application.QaEndpointModels.Item("e1", "GET", "/api/v1/a/{id}", "A_READ", "ACCESS", "USERS",
                true, 3, 6, Instant.parse("2026-10-26T08:00:00Z"), List.of("k1", "=evil"), 2),
                new com.railcab.config.qa.application.QaEndpointModels.Item("e2", "POST", "/api/v1/b", null, "undocumented", "api", false, 0, 0,
                        null, List.of(), 0));
        String[] lines = QaCsvWriter.endpoints(rows).split("\r\n");
        assertThat(lines).hasSize(3);
        assertThat(lines[0]).isEqualTo("method,path,privilegeName,module,subModule,documented,hitCount,callCount,lastHitAt,mappedTestKeys");
        assertThat(lines[1]).isEqualTo("\"GET\",\"/api/v1/a/{id}\",\"A_READ\",\"ACCESS\",\"USERS\",\"true\",\"3\",\"6\",\"2026-10-26T08:00:00Z\",\"k1;=evil\"");
        assertThat(lines[2]).isEqualTo("\"POST\",\"/api/v1/b\",\"\",\"undocumented\",\"api\",\"false\",\"0\",\"0\",\"\",\"\"");
        assertThat(QaCsvWriter.endpoints(List.of()).split("\r\n")).hasSize(1);
    }
}
