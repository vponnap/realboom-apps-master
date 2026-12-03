package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A closed period as the screen shows it. */
public record PeriodCloseView(String id, LocalDate periodEnd, String closedBy, Instant closedAt, String note, List<Row> summary) {

    /** What was posted for one app and posting type. */
    public record Row(String appCode, String journalType, long count, MoneyAmount total) {
    }
}
