package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.CashHandover;

import java.time.Instant;
import java.util.UUID;

/** A cash handover request as shown to staff and administrators. */
public record CashHandoverView(UUID id, String collectorUserId, MoneyAmount amount, String note, String status,
                               Instant requestedAt, String decidedBy, Instant decidedAt, String decisionNote,
                               String appCode, UUID journalId) {

    public static CashHandoverView of(CashHandover h) {
        return new CashHandoverView(h.id(), h.collectorUserId(), ViewFormat.amount(h.amount()), h.note(),
                h.status().name(), h.requestedAt(), h.decidedBy(), h.decidedAt(), h.decisionNote(), h.appCode(), h.journalId());
    }
}
