package com.railcab.franchise.domain.rule;

/**
 * How many money rules there are, by phase, counted over every page of a list. The phases follow the Status column: UPCOMING starts
 * after the day, ENDED ended before it, IN_FORCE is everything else, so the three always add up to {@code total}.
 *
 * @param total    every rule the filter keeps
 * @param inForce  rules in force on the day
 * @param upcoming rules that start after the day
 * @param ended    rules that ended before the day
 */
public record RuleSummary(long total, long inForce, long upcoming, long ended) {
}
