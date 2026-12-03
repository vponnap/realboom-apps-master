package com.railcab.franchise.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.railcab.franchise.application.LocationImportService;
import com.railcab.franchise.application.LocationImportUseCase.Result;
import com.railcab.franchise.adapter.out.persistence.LocationImportHarness;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationCsvParser;

/**
 * Runs {@code ops/seed-locations-from-geo.mjs} with node against the geography shipped with Rider_Web, and feeds its output (and
 * the sample file) to the real import on PostgreSQL. Skipped when node or the geo folder is not available.
 */
class SeedLocationsScriptTest {
    private static final Path SCRIPT = Path.of("ops", "seed-locations-from-geo.mjs");
    private static final Path GEO = Path.of("..", "Rider_Web", "src", "assets", "geo");

    @BeforeAll
    static void nodeAndGeoAreThere() throws Exception {
        assumeTrue(Files.exists(SCRIPT) && Files.exists(GEO.resolve("subdivisions.json")), "the script or the geo folder is missing");
        assumeTrue(node("--version").exitCode == 0, "node is not installed");
    }

    private record Run(int exitCode, String out, String err) {
    }

    private static Run node(String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("node"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String err = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
        return new Run(process.exitValue(), out, err);
    }

    @Test
    void theScriptWritesStatesThenDistrictsInTheImportFormat() throws Exception {
        Run run = node(SCRIPT.toString(), "--countries", "IN");

        assertThat(run.exitCode).as(run.err).isZero();
        List<LocationCsvParser.Row> rows = LocationCsvParser.parse(run.out);
        assertThat(rows).isNotEmpty();
        assertThat(rows.get(0).type()).isEqualTo("STATE");
        assertThat(rows).filteredOn(r -> r.type().equals("STATE")).extracting(LocationCsvParser.Row::code).contains("AP", "KA");
        assertThat(rows).filteredOn(r -> r.type().equals("DISTRICT")).allSatisfy(r -> {
            assertThat(r.parentType()).isEqualTo("STATE");
            assertThat(r.code()).startsWith(r.parentCode() + "-");
        });
        // States come before every district, so a single import (or the chunks in order) always finds the parent.
        int lastState = -1;
        int firstDistrict = Integer.MAX_VALUE;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).type().equals("STATE")) lastState = i;
            else firstDistrict = Math.min(firstDistrict, i);
        }
        assertThat(lastState).isLessThan(firstDistrict);
    }

    @Test
    void theChunksFitTheImportCapAreLoadedInOrderAndLoadingThemAgainChangesNothing(@TempDir Path dir) throws Exception {
        Run run = node(SCRIPT.toString(), "--countries", "IN", "--chunk", "300", "--out", dir.resolve("seed").toString());
        assertThat(run.exitCode).as(run.err).isZero();
        List<Path> files;
        try (var stream = Files.list(dir)) {
            files = stream.sorted().toList();
        }
        assertThat(files).hasSizeGreaterThan(1);
        assertThat(files.get(0).getFileName().toString()).isEqualTo("seed-001.csv");

        LocationImportHarness harness = new LocationImportHarness();
        int total = 0;
        for (Path file : files) {
            String csv = Files.readString(file, StandardCharsets.UTF_8);
            assertThat(LocationCsvParser.parse(csv).size()).isLessThanOrEqualTo(300);
            Result result = harness.importer().importCsv("org-a", "admin", csv, false);
            assertThat(result.errorCount()).as(file.toString()).isZero();
            assertThat(result.applied()).isTrue();
            total += result.created();
        }
        assertThat(harness.count()).isEqualTo(total);
        for (Path file : files) {
            Result again = harness.importer().importCsv("org-a", "admin", Files.readString(file, StandardCharsets.UTF_8), false);
            assertThat(again.created() + again.updated()).isZero();
        }
    }

    @Test
    void theSampleFileImportsOnTopOfTheSeedAndIsLabelledAsASample() throws Exception {
        Run run = node(SCRIPT.toString(), "--countries", "IN");
        assertThat(run.exitCode).isZero();
        String sample = Files.readString(Path.of("ops", "sample-locations-urban.csv"), StandardCharsets.UTF_8);
        assertThat(sample).contains("SAMPLE ONLY");
        assertThat(LocationCsvParser.parse(sample)).isNotEmpty().allSatisfy(r -> assertThat(r.name()).startsWith("SAMPLE ONLY"));

        LocationImportHarness harness = new LocationImportHarness();
        LocationImportService importer = harness.importer();
        Result before = importer.importCsv("org-a", "admin", sample, true);
        assertThat(before.errorCount()).as("the sample's parents are not loaded yet").isPositive();
        // The seed has up to 5000 rows per import; India's states and districts fit in one.
        List<LocationCsvParser.Row> seed = LocationCsvParser.parse(run.out);
        assertThat(seed.size()).isLessThanOrEqualTo(LocationConstants.IMPORT_MAX_ROWS);
        assertThat(importer.importCsv("org-a", "admin", run.out, false).applied()).isTrue();
        Result onTop = importer.importCsv("org-a", "admin", sample, false);
        assertThat(onTop.errorCount()).isZero();
        assertThat(onTop.created()).isEqualTo(LocationCsvParser.parse(sample).size());
    }

    @Test
    void aBadOptionOrCountryFailsWithAMessage() throws Exception {
        Run unknown = node(SCRIPT.toString(), "--countries", "ZZ");
        assertThat(unknown.exitCode).isEqualTo(1);
        assertThat(unknown.err).contains("No subdivisions for country ZZ");
        assertThat(node(SCRIPT.toString(), "--bogus", "x").err).contains("Unknown option --bogus");
        assertThat(node(SCRIPT.toString(), "--chunk", "9000", "--out", "x").err).contains("at most 5000");
        assertThat(node(SCRIPT.toString(), "--chunk", "10").err).contains("needs --out");
        assertThat(node(SCRIPT.toString(), "--geo", "no-such-folder").err).contains("Cannot find");
    }
}
