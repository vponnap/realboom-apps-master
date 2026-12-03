package com.railcab.wallet.adapter.in.web.statement;

import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.application.statement.StatementView;

import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Writes a statement as CSV: UTF-8 without a byte-order mark, CRLF line ends, a header row, an opening-balance row, one row per
 * line and a closing-balance row. Rows are written one at a time to the given writer (nothing is built as one big string).
 * Text cells are protected against spreadsheet formula injection ({@link CsvCells}); amounts are plain decimals.
 */
final class StatementCsvWriter {

    static final List<String> HEADER = List.of("Date", "PostedAtUtc", "Description", "JournalId", "ReferenceType",
            "ReferenceId", "ReversalOfJournalId", "JournalType", "Category", "App", "Credit", "Debit", "BalanceAfter",
            "FranchiseEventId", "FranchiseId", "FranchiseParty", "PlanId", "PlanVersion");

    private static final String EOL = "\r\n";
    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private StatementCsvWriter() {
    }

    /**
     * @param statement the statement with all lines
     * @param out       destination (the caller closes it)
     * @throws IOException when writing fails
     */
    static void write(StatementView statement, Writer out) throws IOException {
        ZoneId zone = ZoneId.of(statement.period().timezone());
        row(out, HEADER.stream().map(CsvCells::text).toList());
        row(out, summaryRow("Opening balance", statement.period().from(), zone, ViewFormat.text(statement.openingBalance())));
        for (StatementView.Line line : statement.lines()) {
            row(out, lineRow(line, zone));
        }
        row(out, summaryRow("Closing balance", statement.period().to(), zone, ViewFormat.text(statement.closingBalance())));
        out.flush();
    }

    private static List<String> summaryRow(String label, String instant, ZoneId zone, String balance) {
        String[] cells = new String[HEADER.size()];
        java.util.Arrays.fill(cells, "");
        cells[0] = local(instant, zone);
        cells[1] = CsvCells.text(instant);
        cells[2] = CsvCells.text(label);
        cells[12] = CsvCells.number(balance);
        return List.of(cells);
    }

    private static List<String> lineRow(StatementView.Line line, ZoneId zone) {
        StatementView.Reference ref = line.reference();
        StatementView.FranchiseTrace trace = line.franchise();
        StatementView.Share share = trace == null || trace.shares().isEmpty() ? null : trace.shares().get(0);
        String parties = trace == null ? null : trace.shares().stream().map(StatementView.Share::party).distinct()
                .collect(Collectors.joining(" + "));
        return List.of(local(line.postedAt(), zone), CsvCells.text(line.postedAt()), CsvCells.text(line.description()),
                CsvCells.text(ref.journalId()), CsvCells.text(ref.referenceType()), CsvCells.text(ref.referenceId()),
                CsvCells.text(ref.reversalOfJournalId()), CsvCells.text(line.journalType()), CsvCells.text(line.category()),
                CsvCells.text(line.appCode()), CsvCells.number(ViewFormat.text(line.credit())), CsvCells.number(ViewFormat.text(line.debit())),
                CsvCells.number(ViewFormat.text(line.balanceAfter())), CsvCells.text(trace == null ? null : trace.eventId()),
                CsvCells.text(trace == null ? null : trace.franchiseId()), CsvCells.text(parties),
                CsvCells.text(share == null ? null : share.planId()),
                CsvCells.number(share == null || share.planVersion() == null ? null : share.planVersion().toString()));
    }

    private static String local(String instant, ZoneId zone) {
        return instant == null ? "" : LOCAL.format(Instant.parse(instant).atZone(zone));
    }

    private static void row(Writer out, List<String> cells) throws IOException {
        out.write(String.join(",", cells));
        out.write(EOL);
    }
}
