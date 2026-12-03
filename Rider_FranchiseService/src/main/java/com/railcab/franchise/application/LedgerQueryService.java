package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;

/** Reads the ledger. Every read is limited to the organization of the session. */
@Service
public class LedgerQueryService implements LedgerQueryUseCase {

    private final LedgerStore ledger;
    /** The zone whose days the "from" and "to" days of a filter are: the business zone (UTC when built without a clock). */
    private final ZoneId zone;

    public LedgerQueryService(LedgerStore ledger) {
        this(ledger, Clock.systemUTC());
    }

    @Autowired
    public LedgerQueryService(LedgerStore ledger, Clock clock) {
        this.ledger = ledger;
        this.zone = clock.getZone();
    }

    @Override
    public Paging.Result<LedgerEntry> entries(String tenantId, Query query, Paging.Query page) {
        return ledger.search(tenantId, filter(query), page);
    }

    @Override
    public Statement statement(String tenantId, Query query) {
        List<LedgerStore.PartyTotal> totals = ledger.totals(tenantId, filter(query));
        List<StatementLine> lines = totals.stream().map(t -> new StatementLine(t.currency(), t.party(), t.amount(), t.entries())).toList();
        Map<String, BigDecimal[]> perCurrency = new LinkedHashMap<>();
        for (LedgerStore.PartyTotal total : totals) {
            BigDecimal[] sums = perCurrency.computeIfAbsent(total.currency(), c -> new BigDecimal[] {zero(), zero()});
            int slot = total.party() == CommissionParty.TAX ? 1 : 0;
            sums[slot] = sums[slot].add(total.amount());
        }
        List<StatementSummary> summaries = new ArrayList<>();
        perCurrency.forEach((currency, sums) -> summaries.add(new StatementSummary(currency, sums[0], sums[1], sums[0].add(sums[1]))));
        return new Statement(query.franchiseId(), query.fromDay(), query.toDay(), lines, summaries);
    }

    private LedgerStore.Filter filter(Query query) {
        if (query.fromDay() != null && query.toDay() != null && query.toDay().isBefore(query.fromDay())) {
            throw FranchiseException.invalid("The end day cannot be before the start day");
        }
        return new LedgerStore.Filter(query.franchiseId(), query.party(), query.partyRef(), query.eventType(),
                query.fromDay() == null ? null : query.fromDay().atStartOfDay(zone).toInstant(),
                query.toDay() == null ? null : query.toDay().plusDays(1).atStartOfDay(zone).toInstant());
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(CommissionConstants.MONEY_SCALE);
    }
}
