package com.railcab.franchise.domain.deal;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Pure rules over the versions of one agent's deal. */
public final class AgentDealRules {

    private AgentDealRules() {
    }

    /** The version that applies on the day: the latest one that has started. Accrual must use this with the event's day, never today's. */
    public static Optional<AgentDeal> inEffectOn(List<AgentDeal> versions, LocalDate day) {
        return versions.stream().filter(d -> !d.effectiveFrom().isAfter(day)).max(Comparator.comparing(AgentDeal::effectiveFrom));
    }

    /** The versions announced but not started yet, earliest first. */
    public static List<AgentDeal> upcoming(List<AgentDeal> versions, LocalDate today) {
        return versions.stream().filter(d -> d.effectiveFrom().isAfter(today)).sorted(Comparator.comparing(AgentDeal::effectiveFrom)).toList();
    }
}
