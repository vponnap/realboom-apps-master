package com.railcab.franchise.domain.rule;

import java.time.LocalDate;

import com.railcab.franchise.domain.FranchiseException;

/**
 * What may change in a rule that already exists, so that a rule in force (which signed franchises and posted entries rely on)
 * is never rewritten: a rule that has not started can be edited freely, one in force can only be closed (its end date set),
 * one that has ended cannot change. A new rate is a new row.
 */
public final class EditPolicy {

    private EditPolicy() {
    }

    /**
     * @param today        the day, from the injected clock
     * @param currentFrom  start of the stored rule
     * @param currentTo    end of the stored rule, or null
     * @param unchanged    true when the edit changes nothing except possibly the period
     * @param newFrom      start asked for
     * @param newTo        end asked for, or null
     * @throws FranchiseException (CONFLICT) when the rule is in force or ended and the edit changes more than the end date;
     *                            (INVALID) when the end date would rewrite history
     */
    public static void check(LocalDate today, LocalDate currentFrom, LocalDate currentTo, boolean unchanged, LocalDate newFrom, LocalDate newTo) {
        if (currentTo != null && currentTo.isBefore(today)) {
            throw FranchiseException.conflict("This rule has ended and cannot be changed; add a new one");
        }
        if (currentFrom.isAfter(today)) {
            if (newFrom.isBefore(today)) {
                throw FranchiseException.invalid("A rule that has not started cannot be moved to a day in the past");
            }
            return;
        }
        if (!unchanged || !newFrom.equals(currentFrom)) {
            throw FranchiseException.conflict("This rule is in force: only its end date can change; add a new rule for a new rate");
        }
        if (newTo != null && newTo.isBefore(today)) {
            throw FranchiseException.invalid("A rule in force cannot be ended on a day in the past");
        }
    }

    /**
     * @throws FranchiseException (INVALID) when the start is missing or the end is before it
     */
    public static void requireValidPeriod(LocalDate from, LocalDate to) {
        if (from == null) {
            throw FranchiseException.invalid("The start day is required");
        }
        if (to != null && to.isBefore(from)) {
            throw FranchiseException.invalid("The end day cannot be before the start day");
        }
    }
}
