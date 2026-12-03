package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.time.Instant;

/** An alert as the screen shows it. */
public record AlertView(String id, String type, String appCode, String subjectRef, MoneyAmount amount, String message,
                        String status, Instant createdAt, boolean notified, String acknowledgedBy, Instant acknowledgedAt) {
}
