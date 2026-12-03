package com.railcab.wallet.application.statement;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/**
 * An account statement for one calendar month, as the API returns it. Amounts are 2-decimal strings, instants ISO-8601 UTC.
 * "Credit" is a movement that increases the account's balance and "debit" one that decreases it, so
 * {@code opening + credits - debits = closing} holds for every account type.
 *
 * @param account         the account
 * @param period          the month and its bounds
 * @param openingBalance  balance at the start of the month
 * @param closingBalance  balance at the end of the month (the ledger's recorded balance)
 * @param totals          credits, debits and line count of the WHOLE month (not just this page)
 * @param categories      per-category summary of the whole month
 * @param reconciled      true when opening + credits - debits equals the closing balance
 * @param lines           one page of lines, oldest first
 * @param page            zero-based page
 * @param size            page size
 * @param totalLines      lines in the whole month
 * @param totalPages      pages
 * @param generatedAt     when the statement was produced (the service clock)
 */
public record StatementView(Account account, Period period, MoneyAmount openingBalance, MoneyAmount closingBalance, Totals totals,
                            List<CategoryRow> categories, boolean reconciled, List<Line> lines, int page, int size,
                            long totalLines, int totalPages, String generatedAt) {

    /**
     * @param accountId   account id
     * @param accountNo   account number
     * @param accountType CUSTOMER_WALLET, AGENT_FLOAT, ...
     * @param ownerId     the person
     * @param appCode     the app filter of this statement, or null for all apps
     * @param currency    currency code (credits are INR-valued)
     * @param normalSide  side that increases the balance
     */
    public record Account(String accountId, String accountNo, String accountType, String ownerId, String appCode,
                          String currency, String normalSide) {
    }

    /**
     * @param month    {@code YYYY-MM}
     * @param from     first instant of the month in the statement zone, as UTC (inclusive)
     * @param to       first instant of the next month, as UTC (exclusive)
     * @param timezone zone whose midnight bounds the month
     */
    public record Period(String month, String from, String to, String timezone) {
    }

    /**
     * @param credits total of the movements that increased the balance
     * @param debits  total of the movements that decreased it
     * @param count   number of lines
     */
    public record Totals(MoneyAmount credits, MoneyAmount debits, long count) {
    }

    /**
     * @param category StatementCategory name
     * @param credits  credits of the category
     * @param debits   debits of the category
     * @param count    lines of the category
     */
    public record CategoryRow(String category, MoneyAmount credits, MoneyAmount debits, long count) {
    }

    /**
     * One line.
     *
     * @param entryId        ledger entry id
     * @param postedAt       when it was posted
     * @param description    what it was, in words
     * @param reference      ids to trace it
     * @param journalType    journal type
     * @param category       StatementCategory name
     * @param appCode        app
     * @param credit         amount that increased the balance, or null
     * @param debit          amount that decreased it, or null
     * @param balanceAfter   balance after this line (opening plus the lines up to and including it)
     * @param franchise      franchise trace when the line is a franchise commission, else null
     */
    public record Line(String entryId, String postedAt, String description, Reference reference, String journalType,
                       String category, String appCode, MoneyAmount credit, MoneyAmount debit, MoneyAmount balanceAfter,
                       FranchiseTrace franchise) {
    }

    /**
     * @param journalId          journal id
     * @param referenceType      business reference type (for example FRANCHISE_EVENT, RIDE, PAYMENT)
     * @param referenceId        business reference id (for example the franchise event id)
     * @param reversalOfJournalId journal this line reverses, or null
     * @param journalStatus      POSTED or REVERSED (an original that was later reversed)
     * @param correlationId      correlation id of the request that posted it, or null
     */
    public record Reference(String journalId, String referenceType, String referenceId, String reversalOfJournalId,
                            String journalStatus, String correlationId) {
    }

    /**
     * Where a franchise commission line came from: the franchise ledger entry is the one with the same event id, party and
     * recipient. Only the account holder's own shares are shown.
     *
     * @param eventId     franchise ledger event id
     * @param franchiseId franchise
     * @param shares      the holder's share(s) in the event
     */
    public record FranchiseTrace(String eventId, String franchiseId, List<Share> shares) {
    }

    /**
     * @param party       OWNER, AGENT, REFERRER, MEMBER_CASHBACK ...
     * @param partyRef    the franchise ledger's party reference (the person)
     * @param amount      the share
     * @param planId      plan that produced it, or null
     * @param planVersion version of the plan, or null
     */
    public record Share(String party, String partyRef, MoneyAmount amount, String planId, Integer planVersion) {
    }

    /**
     * The months of an account that have activity (for a month picker).
     *
     * @param account  the account
     * @param timezone zone used to cut months
     * @param months   newest first
     */
    public record Months(Account account, String timezone, List<MonthActivity> months) {
    }

    /**
     * @param month {@code YYYY-MM}
     * @param count lines in the month
     */
    public record MonthActivity(String month, long count) {
    }

    /**
     * A year at a glance.
     *
     * @param account       the account
     * @param year          the year
     * @param timezone      zone used to cut months
     * @param openingBalance balance at the start of the year
     * @param closingBalance balance at the end of the year
     * @param months        always 12 rows, January to December
     * @param reconciled    true when every month rolls forward from the previous one
     */
    public record YearSummary(Account account, int year, String timezone, MoneyAmount openingBalance, MoneyAmount closingBalance,
                              List<MonthRow> months, boolean reconciled) {
    }

    /**
     * @param month          {@code YYYY-MM}
     * @param openingBalance balance at the start of the month
     * @param credits        credits of the month
     * @param debits         debits of the month
     * @param closingBalance balance at the end of the month
     * @param count          lines of the month
     */
    public record MonthRow(String month, MoneyAmount openingBalance, MoneyAmount credits, MoneyAmount debits, MoneyAmount closingBalance,
                           long count) {
    }
}
