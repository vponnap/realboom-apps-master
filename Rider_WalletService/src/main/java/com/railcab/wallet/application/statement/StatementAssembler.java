package com.railcab.wallet.application.statement;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.application.port.StatementReadPort;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.StatementCategory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Pure arithmetic and mapping of a statement: totals, the category summary and the line text. It holds no business rule of its
 * own and no state; the amounts are summed as {@link BigDecimal} and only formatted (2 decimals) at the edge.
 */
final class StatementAssembler {

    private StatementAssembler() {
    }

    /** Credits, debits and count of a set of flows, kept unformatted for the reconciliation check. */
    record Sums(BigDecimal credits, BigDecimal debits, long count) {
    }

    /**
     * @param flows  entries grouped by journal type and direction
     * @param normal the side that increases the account
     * @return credits (increases), debits (decreases) and the number of lines
     */
    static Sums sums(List<StatementReadPort.Flow> flows, Direction normal) {
        BigDecimal credits = BigDecimal.ZERO;
        BigDecimal debits = BigDecimal.ZERO;
        long count = 0;
        for (StatementReadPort.Flow flow : flows) {
            if (flow.direction() == normal) {
                credits = credits.add(flow.amount());
            } else {
                debits = debits.add(flow.amount());
            }
            count += flow.count();
        }
        return new Sums(credits, debits, count);
    }

    /**
     * @param flows  entries grouped by journal type and direction
     * @param normal the side that increases the account
     * @return one row per category that has lines, in category order
     */
    static List<StatementView.CategoryRow> categories(List<StatementReadPort.Flow> flows, Direction normal) {
        Map<StatementCategory, List<StatementReadPort.Flow>> byCategory = flows.stream()
                .collect(Collectors.groupingBy(f -> StatementCategory.ofName(f.journalType()),
                        () -> new EnumMap<>(StatementCategory.class), Collectors.toList()));
        List<StatementView.CategoryRow> rows = new ArrayList<>();
        byCategory.forEach((category, list) -> {
            Sums sums = sums(list, normal);
            rows.add(new StatementView.CategoryRow(category.name(), ViewFormat.amount(sums.credits()),
                    ViewFormat.amount(sums.debits()), sums.count()));
        });
        return rows;
    }

    /**
     * @param row     the stored line with its running balance
     * @param normal  the side that increases the account
     * @param ownerId the account holder (selects their share of a franchise commission)
     * @return the line as the API shows it
     */
    static StatementView.Line line(StatementReadPort.Row row, Direction normal, String ownerId) {
        StatementCategory category = StatementCategory.ofName(row.journalType());
        StatementView.FranchiseTrace trace = category == StatementCategory.FRANCHISE_COMMISSION
                ? FranchiseTraceReader.read(row.referenceId(), row.franchiseMetadata(), ownerId) : null;
        boolean increase = row.direction() == normal;
        MoneyAmount amount = ViewFormat.amount(row.amount());
        return new StatementView.Line(row.entryId().toString(), ViewFormat.time(row.postedAt()), description(row, category, trace),
                new StatementView.Reference(row.journalId().toString(), row.referenceType(), row.referenceId(),
                        ViewFormat.id(row.reversalOfJournalId()), row.journalStatus(), row.correlationId()),
                row.journalType(), category.name(), row.appCode(), increase ? amount : null, increase ? null : amount,
                ViewFormat.amount(row.balanceAfter()), trace);
    }

    /** The text of a line: the journal's own description, or one made from the category, party and reference. */
    static String description(StatementReadPort.Row row, StatementCategory category, StatementView.FranchiseTrace trace) {
        if (trace != null) {
            String parties = trace.shares().stream().map(StatementView.Share::party).distinct()
                    .collect(Collectors.joining(" + "));
            return StatementConstants.FRANCHISE_LINE_PREFIX + (parties.isEmpty() ? "" : " - " + parties + " share")
                    + ", event " + trace.eventId();
        }
        if (row.description() != null && !row.description().isBlank()) {
            return row.description();
        }
        if (row.reversalOfJournalId() != null) {
            return StatementConstants.CATEGORY_LABELS.get(StatementCategory.REVERSAL) + " of journal "
                    + row.reversalOfJournalId();
        }
        String label = StatementConstants.CATEGORY_LABELS.getOrDefault(category, StatementConstants.FALLBACK_DESCRIPTION);
        return row.referenceId() == null ? label : label + " " + row.referenceId();
    }
}
