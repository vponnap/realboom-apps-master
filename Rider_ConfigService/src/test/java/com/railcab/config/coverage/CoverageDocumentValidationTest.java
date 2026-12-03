package com.railcab.config.coverage;

import static com.railcab.config.coverage.CoverageTestDocuments.document;
import static com.railcab.config.coverage.CoverageTestDocuments.figure;
import static com.railcab.config.coverage.CoverageTestDocuments.missing;
import static com.railcab.config.coverage.CoverageTestDocuments.project;
import static com.railcab.config.coverage.CoverageTestDocuments.projects;
import static com.railcab.config.coverage.CoverageTestDocuments.valid;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.coverage.domain.CoverageDocumentValidator;
import com.railcab.config.coverage.domain.CoverageSummaryCalculator;
import com.railcab.config.coverage.domain.CoverageValidationException;

/** Unit tests of the document validation rules and the summary computation (no Spring, no database). */
class CoverageDocumentValidationTest {

    private static List<String> problems(Map<String, Object> doc) {
        return catchProblems(doc);
    }

    private static List<String> catchProblems(Map<String, Object> doc) {
        try {
            CoverageDocumentValidator.validate(doc);
            return List.of();
        } catch (CoverageValidationException ex) {
            return ex.getProblems();
        }
    }

    @Test
    void aCollectorDocumentIsAccepted() {
        assertThatCode(() -> CoverageDocumentValidator.validate(valid())).doesNotThrowAnyException();
    }

    @Test
    void nullDocumentIsRejected() {
        assertThat(problems(null)).hasSize(1);
    }

    @Test
    void schemaVersionMustBeOne() {
        Map<String, Object> d = valid();
        d.put("schemaVersion", 2);
        assertThat(problems(d)).anyMatch(p -> p.startsWith("schemaVersion"));
        d.remove("schemaVersion");
        assertThat(problems(d)).anyMatch(p -> p.startsWith("schemaVersion"));
    }

    @Test
    void projectCountMustBeBetweenOneAndOneHundred() {
        Map<String, Object> d = valid();
        projects(d).clear();
        assertThat(problems(d)).anyMatch(p -> p.startsWith("projects"));
        for (int i = 0; i < 101; i++) {
            projects(d).add(project("P" + i, 80, 80));
        }
        assertThat(problems(d)).anyMatch(p -> p.startsWith("projects"));
        projects(d).remove(0);
        assertThat(problems(d)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "has space", "a/b", "bad*", "ünï"})
    void badProjectKeysAreRejected(String key) {
        Map<String, Object> d = document(project(key, 80, 80));
        assertThat(problems(d)).anyMatch(p -> p.contains(".key"));
    }

    @Test
    void aKeyOfEightyCharactersPassesAndEightyOneFails() {
        assertThat(problems(document(project("a".repeat(80), 80, 80)))).isEmpty();
        assertThat(problems(document(project("a".repeat(81), 80, 80)))).isNotEmpty();
    }

    @Test
    void duplicateProjectKeysAreRejected() {
        Map<String, Object> d = document(project("Rider_UAM", 80, 80), project("Rider_UAM", 81, 81));
        assertThat(problems(d)).anyMatch(p -> p.contains("duplicate"));
    }

    @Test
    void kindAndStatusAreClosedSets() {
        Map<String, Object> p = project("X", 80, 80);
        p.put("kind", "mobile");
        p.put("status", "partial");
        assertThat(problems(document(p))).anyMatch(s -> s.contains(".kind")).anyMatch(s -> s.contains(".status"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void percentagesMustBeWithinZeroAndOneHundred() {
        for (double bad : new double[] {-0.01, 100.01, 250}) {
            Map<String, Object> p = project("X", 80, 80);
            ((Map<String, Object>) ((Map<String, Object>) p.get("metrics")).get("lines")).put("pct", bad);
            assertThat(problems(document(p))).as("pct %s", bad).anyMatch(s -> s.contains("pct"));
        }
        for (double ok : new double[] {0, 100}) {
            assertThat(problems(document(project("X", ok, ok)))).isEmpty();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void coveredMayNotExceedTotalOrBeNegative() {
        Map<String, Object> p = project("X", 80, 80);
        Map<String, Object> lines = (Map<String, Object>) ((Map<String, Object>) p.get("metrics")).get("lines");
        lines.put("covered", 101);
        lines.put("total", 100);
        assertThat(problems(document(p))).anyMatch(s -> s.contains("covered must not exceed total"));
        lines.put("covered", -1);
        assertThat(problems(document(p))).anyMatch(s -> s.contains("non-negative"));
        lines.put("covered", 1.5);
        assertThat(problems(document(p))).anyMatch(s -> s.contains("non-negative"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void okProjectNeedsLinesAndBranches() {
        Map<String, Object> p = project("X", 80, 80);
        ((Map<String, Object>) p.get("metrics")).remove("branches");
        assertThat(problems(document(p))).anyMatch(s -> s.contains("branches"));
        p.put("metrics", null);
        assertThat(problems(document(p))).anyMatch(s -> s.contains("required when status is ok"));
    }

    @Test
    void missingProjectMustNotCarryMetrics() {
        Map<String, Object> m = missing("X");
        m.put("metrics", project("Y", 80, 80).get("metrics"));
        assertThat(problems(document(m))).anyMatch(s -> s.contains("null when status is missing"));
        assertThat(problems(document(missing("X")))).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void groupsAreBoundedAndEmptyGroupsAreFine() {
        Map<String, Object> p = project("X", 80, 80);
        List<Object> groups = (List<Object>) p.get("groups");
        groups.clear();
        assertThat(problems(document(p))).isEmpty();
        for (int i = 0; i < 60; i++) {
            groups.add(Map.of("name", "g" + i, "lines", figure(50)));
        }
        assertThat(problems(document(p))).isEmpty();
        groups.add(Map.of("name", "one-too-many", "lines", figure(50)));
        assertThat(problems(document(p))).anyMatch(s -> s.contains("at most 60"));
    }

    @Test
    void groupNeedsANameAndLines() {
        Map<String, Object> p = project("X", 80, 80);
        p.put("groups", new ArrayList<>(List.of(Map.of("name", " "), Map.of("name", "ok", "lines", figure(10)))));
        assertThat(problems(document(p))).anyMatch(s -> s.contains("[0].name")).anyMatch(s -> s.contains("[0].lines"));
    }

    @Test
    void thresholdsAreRequiredAndOrdered() {
        Map<String, Object> d = valid();
        d.put("thresholds", Map.of("floor", 95, "target", 90));
        assertThat(problems(d)).anyMatch(s -> s.contains("floor must not exceed target"));
        d.remove("thresholds");
        assertThat(problems(d)).anyMatch(s -> s.startsWith("thresholds"));
    }

    @Test
    void generatedAtMustBeATimestamp() {
        Map<String, Object> d = valid();
        d.put("generatedAt", "yesterday");
        assertThat(problems(d)).anyMatch(s -> s.startsWith("generatedAt"));
    }

    @Test
    void theNumberOfReportedProblemsIsBounded() {
        Map<String, Object> d = document();
        for (int i = 0; i < 100; i++) {
            Map<String, Object> p = project("bad key " + i, 80, 80);
            p.put("kind", "x");
            p.put("status", "y");
            projects(d).add(p);
        }
        assertThatThrownBy(() -> CoverageDocumentValidator.validate(d))
                .isInstanceOfSatisfying(CoverageValidationException.class, ex -> assertThat(ex.getProblems()).hasSize(20));
    }

    // ------------------------------------------------------------------ summary

    @SafeVarargs
    private static CoverageSummaryCalculator.Counts counts(Map<String, Object>... projects) {
        return CoverageSummaryCalculator.compute(document(projects));
    }

    @Test
    void floorBoundaryIsExclusiveAtSeventy() {
        assertThat(counts(project("a", 69.99, 99)).belowFloorCount()).isEqualTo(1);
        assertThat(counts(project("a", 70, 70)).belowFloorCount()).isZero();
        assertThat(counts(project("a", 99, 69.99)).belowFloorCount()).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void targetBoundaryIsInclusiveAtNinety() {
        assertThat(counts(project("a", 89.99, 95)).atTargetCount()).isZero();
        assertThat(counts(project("a", 90, 90)).atTargetCount()).isEqualTo(1);
        assertThat(counts(project("a", 95, 89.99)).atTargetCount()).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingProjectsOnlyCountAsMissing() {
        CoverageSummaryCalculator.Counts c = counts(project("a", 95, 95), project("b", 50, 80), project("c", 75, 75),
                missing("d"), missing("e"));
        assertThat(c.projectCount()).isEqualTo(5);
        assertThat(c.okCount()).isEqualTo(3);
        assertThat(c.missingCount()).isEqualTo(2);
        assertThat(c.belowFloorCount()).isEqualTo(1);
        assertThat(c.atTargetCount()).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void countsUseTheDocumentsOwnThresholds() {
        Map<String, Object> d = document(project("a", 60, 60));
        d.put("thresholds", Map.of("floor", 50, "target", 60));
        CoverageSummaryCalculator.Counts c = CoverageSummaryCalculator.compute(d);
        assertThat(c.belowFloorCount()).isZero();
        assertThat(c.atTargetCount()).isEqualTo(1);
    }
}
