package com.railcab.franchise.domain.subscription;

import java.time.LocalDate;

/** How long one paid period of a driver subscription lasts. */
public enum SubscriptionPeriod {
    DAILY, WEEKLY, MONTHLY;

    /** @return the first day after a period that starts on {@code start} (the period ends at the start of that day) */
    public LocalDate endOf(LocalDate start) {
        return switch (this) {
            case DAILY -> start.plusDays(1);
            case WEEKLY -> start.plusWeeks(1);
            case MONTHLY -> start.plusMonths(1);
        };
    }
}
