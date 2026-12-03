package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;

/** Reads the shadow-mode ledger: entries, and the commission statement (totals per party for a period). Nothing here changes the ledger. */
public interface LedgerQueryUseCase {

    /**
     * Which entries. Every part is optional. {@code fromDay} and {@code toDay} are UTC days, both included.
     *
     * @param partyRef the person or account the entry is booked to (a user id for OWNER, AGENT, REFERRER, MEMBER_CASHBACK)
     */
    record Query(String franchiseId, CommissionParty party, String partyRef, String eventType, LocalDate fromDay, LocalDate toDay) {

        /** The same query limited to one person. */
        public Query forPerson(String userId) {
            return new Query(franchiseId, party, userId, eventType, fromDay, toDay);
        }
    }

    /** One party's total in one currency, with the number of entries behind it. */
    record StatementLine(String currency, CommissionParty party, BigDecimal amount, long entries) {
    }

    /**
     * Per currency: {@code net} is everything booked to the parties (the taxable part), {@code gst} what was booked to the TAX party
     * (never shared), {@code gross} is {@code net + gst}. Reversals are included, so a refunded payment nets to zero.
     */
    record StatementSummary(String currency, BigDecimal net, BigDecimal gst, BigDecimal gross) {
    }

    /** The statement for a period: a line per currency and party, and a summary per currency. */
    record Statement(String franchiseId, LocalDate fromDay, LocalDate toDay, List<StatementLine> lines, List<StatementSummary> summaries) {
    }

    /** Entries newest first, one page. */
    Paging.Result<LedgerEntry> entries(String tenantId, Query query, Paging.Query page);

    Statement statement(String tenantId, Query query);
}
