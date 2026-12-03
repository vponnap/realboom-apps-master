package com.railcab.wallet.application.port;

import com.railcab.wallet.domain.model.Direction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Read model of account statements. Every method is scoped to one account the caller has already proven to be theirs (or an
 * admin's own organization's); a null {@code app} means all apps. Lines are ordered {@code posted_at, id} (oldest first), the
 * stable order the running balance is computed in.
 */
public interface StatementReadPort {

    /**
     * Entries of one journal type and direction, summed.
     *
     * @param journalType journal type name
     * @param direction   entry direction
     * @param amount      sum of the amounts
     * @param count       number of entries
     */
    record Flow(String journalType, Direction direction, BigDecimal amount, long count) {
    }

    /**
     * One statement line as stored, with the running balance already computed by the database.
     *
     * @param franchiseMetadata journal metadata of a FRANCHISE_COMMISSION journal, otherwise null
     * @param balanceAfter      opening balance plus the movements up to and including this line
     */
    record Row(UUID entryId, UUID journalId, Instant postedAt, String journalType, Direction direction, BigDecimal amount,
               String appCode, String description, String referenceType, String referenceId, UUID reversalOfJournalId,
               String journalStatus, String correlationId, Map<String, Object> franchiseMetadata, BigDecimal balanceAfter) {
    }

    /**
     * Lines of one month.
     *
     * @param month {@code YYYY-MM}
     * @param count entries
     */
    record MonthCount(String month, long count) {
    }

    /**
     * Entries of one month and direction, summed.
     *
     * @param month     {@code YYYY-MM}
     * @param direction entry direction
     * @param amount    sum
     * @param count     entries
     */
    record MonthFlow(String month, Direction direction, BigDecimal amount, long count) {
    }

    /**
     * @return the net movement (increases minus decreases, by the account's normal side) of the entries posted before the
     *         instant: the balance the entries alone add up to
     */
    BigDecimal netBefore(UUID accountId, Direction normalSide, String app, Instant before);

    /** @return the balance recorded on the last entry posted before the instant, if there is one */
    Optional<BigDecimal> recordedBalanceBefore(UUID accountId, Instant before);

    /** @return the entries in [from, to) grouped by journal type and direction (the whole range, never paged) */
    List<Flow> flows(UUID accountId, String app, Instant from, Instant to);

    /**
     * @param opening balance before the first entry of the range; each row's balanceAfter is opening plus the movements up to it
     * @return a page of the entries in [from, to), oldest first
     */
    List<Row> lines(UUID accountId, Direction normalSide, String app, Instant from, Instant to, BigDecimal opening,
                    int offset, int limit);

    /** @return the months (in the zone) with entries, newest first */
    List<MonthCount> activeMonths(UUID accountId, String zone);

    /** @return the entries in [from, to) grouped by month (in the zone) and direction */
    List<MonthFlow> monthFlows(UUID accountId, String app, String zone, Instant from, Instant to);
}
