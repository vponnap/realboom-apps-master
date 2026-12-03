package com.rider.rideservice.statemachine;

import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.exception.BookingException;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Single source of truth for every valid ride lifecycle transition, per HLD §4.2.
 *
 * ┌─────────────────────┬───────────────────────────────┬──────────────────────┐
 * │ FROM                │ EVENT                         │ TO                   │
 * ├─────────────────────┼───────────────────────────────┼──────────────────────┤
 * │ (initial)           │ ride_created                  │ CREATED              │
 * │ (initial)           │ ride_scheduled                │ SCHEDULED            │
 * │ SCHEDULED           │ scheduled_activated           │ CREATED              │
 * │ SCHEDULED           │ cancelled_scheduled_by_rider  │ CANCELLED            │
 * │ CREATED             │ search_started                │ SEARCHING            │
 * │ CREATED             │ cancelled_by_rider            │ CANCELLED            │
 * │ SEARCHING           │ driver_assigned               │ DRIVER_ASSIGNED      │
 * │ SEARCHING           │ no_driver_found               │ NO_DRIVER            │
 * │ SEARCHING           │ search_expired                │ EXPIRED              │
 * │ SEARCHING           │ cancelled_by_rider             │ CANCELLED            │
 * │ DRIVER_ASSIGNED     │ driver_accepted               │ DRIVER_ACCEPTED      │
 * │ DRIVER_ASSIGNED     │ driver_declined               │ SEARCHING            │
 * │ DRIVER_ASSIGNED     │ cancelled_by_rider             │ CANCELLED            │
 * │ DRIVER_ACCEPTED     │ driver_arriving               │ DRIVER_ARRIVING      │
 * │ DRIVER_ACCEPTED     │ cancelled_by_rider             │ CANCELLED            │
 * │ DRIVER_ARRIVING     │ driver_at_pickup              │ DRIVER_AT_PICKUP     │
 * │ DRIVER_ARRIVING     │ cancelled_by_rider             │ CANCELLED            │
 * │ DRIVER_AT_PICKUP    │ ride_started                  │ RIDE_STARTED         │
 * │ DRIVER_AT_PICKUP    │ cancelled_by_rider             │ CANCELLED            │
 * │ RIDE_STARTED        │ ride_completed                │ RIDE_COMPLETED       │
 * │ RIDE_STARTED        │ early_drop_requested          │ EARLY_DROP_REQUESTED │
 * │ EARLY_DROP_REQUESTED│ early_drop_accepted           │ RIDE_COMPLETED       │
 * │ EARLY_DROP_REQUESTED│ early_drop_auto_accepted      │ RIDE_COMPLETED       │
 * │ EARLY_DROP_REQUESTED│ early_drop_escalated          │ RIDE_COMPLETED       │
 * │ EARLY_DROP_REQUESTED│ early_drop_declined           │ RIDE_STARTED         │
 * │ EARLY_DROP_REQUESTED│ early_drop_auto_declined      │ RIDE_STARTED         │
 * │ EARLY_DROP_REQUESTED│ cancelled_by_rider            │ CANCELLED            │
 * │ RIDE_COMPLETED      │ payment_pending               │ PAYMENT_PENDING      │
 * │ PAYMENT_PENDING     │ payment_completed             │ PAYMENT_COMPLETED    │
 * │ PAYMENT_PENDING     │ payment_failed                │ PAYMENT_FAILED       │
 * │ PAYMENT_FAILED      │ payment_retry_completed       │ PAYMENT_COMPLETED    │
 * │ PAYMENT_FAILED      │ closed_unpaid                 │ CLOSED               │
 * │ PAYMENT_COMPLETED   │ closed                        │ CLOSED               │
 * └─────────────────────┴───────────────────────────────┴──────────────────────┘
 *
 * Every state that allows cancelled_by_rider also allows cancelled_by_driver and
 * cancelled_by_system (same target, CANCELLED) so the lifecycle log records WHO cancelled.
 * Any transition not in this table is invalid by definition.
 * Adding a new event or status requires ONE edit — the TRANSITIONS list below.
 */
@Component
public class RideStateMachine {

    private static final List<RideTransition> TRANSITIONS = List.of(

        // ── Initial creation (no prior state) ─────────────────────────────────
        new RideTransition(null,                          "ride_created",                 RideStatus.CREATED),
        new RideTransition(null,                          "ride_scheduled",               RideStatus.SCHEDULED),

        // ── Scheduled lifecycle ───────────────────────────────────────────────
        new RideTransition(RideStatus.SCHEDULED,          "scheduled_activated",          RideStatus.CREATED),
        new RideTransition(RideStatus.SCHEDULED,          "cancelled_scheduled_by_rider",  RideStatus.CANCELLED),

        // ── Dispatch kickoff ──────────────────────────────────────────────────
        new RideTransition(RideStatus.CREATED,            "search_started",               RideStatus.SEARCHING),
        new RideTransition(RideStatus.CREATED,            "cancelled_by_rider",            RideStatus.CANCELLED),
        new RideTransition(RideStatus.CREATED,            "cancelled_by_driver", RideStatus.CANCELLED),
        new RideTransition(RideStatus.CREATED,            "cancelled_by_system", RideStatus.CANCELLED),

        // ── Driver search ─────────────────────────────────────────────────────
        new RideTransition(RideStatus.SEARCHING,          "driver_assigned",               RideStatus.DRIVER_ASSIGNED),
        new RideTransition(RideStatus.SEARCHING,          "no_driver_found",               RideStatus.NO_DRIVER),
        new RideTransition(RideStatus.SEARCHING,          "search_expired",                RideStatus.EXPIRED),
        new RideTransition(RideStatus.SEARCHING,          "cancelled_by_rider",            RideStatus.CANCELLED),
        new RideTransition(RideStatus.SEARCHING,          "cancelled_by_driver", RideStatus.CANCELLED),
        new RideTransition(RideStatus.SEARCHING,          "cancelled_by_system", RideStatus.CANCELLED),

        // ── Assignment / acceptance ───────────────────────────────────────────
        new RideTransition(RideStatus.DRIVER_ASSIGNED,    "driver_accepted",               RideStatus.DRIVER_ACCEPTED),
        new RideTransition(RideStatus.DRIVER_ASSIGNED,    "driver_declined",               RideStatus.SEARCHING),
        new RideTransition(RideStatus.DRIVER_ASSIGNED,    "cancelled_by_rider",            RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_ASSIGNED,    "cancelled_by_driver", RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_ASSIGNED,    "cancelled_by_system", RideStatus.CANCELLED),

        // ── Driver en route to pickup ─────────────────────────────────────────
        new RideTransition(RideStatus.DRIVER_ACCEPTED,    "driver_arriving",               RideStatus.DRIVER_ARRIVING),
        new RideTransition(RideStatus.DRIVER_ACCEPTED,    "cancelled_by_rider",            RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_ACCEPTED,    "cancelled_by_driver", RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_ACCEPTED,    "cancelled_by_system", RideStatus.CANCELLED),

        new RideTransition(RideStatus.DRIVER_ARRIVING,    "driver_at_pickup",              RideStatus.DRIVER_AT_PICKUP),
        new RideTransition(RideStatus.DRIVER_ARRIVING,    "cancelled_by_rider",            RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_ARRIVING,    "cancelled_by_driver", RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_ARRIVING,    "cancelled_by_system", RideStatus.CANCELLED),

        new RideTransition(RideStatus.DRIVER_AT_PICKUP,   "ride_started",                  RideStatus.RIDE_STARTED),
        new RideTransition(RideStatus.DRIVER_AT_PICKUP,   "cancelled_by_rider",            RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_AT_PICKUP,   "cancelled_by_driver", RideStatus.CANCELLED),
        new RideTransition(RideStatus.DRIVER_AT_PICKUP,   "cancelled_by_system", RideStatus.CANCELLED),

        // ── Trip + payment ────────────────────────────────────────────────────
        new RideTransition(RideStatus.RIDE_STARTED,       "ride_completed",                RideStatus.RIDE_COMPLETED),

        // ── Early drop: the driver asks to end the trip away from the drop point, the customer decides ──
        new RideTransition(RideStatus.RIDE_STARTED,         "early_drop_requested",      RideStatus.EARLY_DROP_REQUESTED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_accepted",       RideStatus.RIDE_COMPLETED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_auto_accepted",  RideStatus.RIDE_COMPLETED),
        // unanswered (timeout ESCALATE) or disputed on the confirmation call: completed with an OPEN dispute
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_escalated",      RideStatus.RIDE_COMPLETED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_declined",       RideStatus.RIDE_STARTED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_auto_declined",  RideStatus.RIDE_STARTED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "cancelled_by_rider",        RideStatus.CANCELLED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "cancelled_by_driver",       RideStatus.CANCELLED),
        new RideTransition(RideStatus.EARLY_DROP_REQUESTED, "cancelled_by_system",       RideStatus.CANCELLED),

        new RideTransition(RideStatus.RIDE_COMPLETED,     "payment_pending",               RideStatus.PAYMENT_PENDING),
        new RideTransition(RideStatus.PAYMENT_PENDING,    "payment_completed",             RideStatus.PAYMENT_COMPLETED),
        new RideTransition(RideStatus.PAYMENT_PENDING,    "payment_failed",                RideStatus.PAYMENT_FAILED),
        new RideTransition(RideStatus.PAYMENT_FAILED,     "payment_retry_completed",       RideStatus.PAYMENT_COMPLETED),
        new RideTransition(RideStatus.PAYMENT_FAILED,     "closed_unpaid",                 RideStatus.CLOSED),
        new RideTransition(RideStatus.PAYMENT_COMPLETED,  "closed",                        RideStatus.CLOSED)
    );

    // ── Indexes ───────────────────────────────────────────────────────────────

    /** (fromState:eventName) → transition — O(1) event-driven lookup */
    private static final Map<String, RideTransition> EVENT_INDEX;

    /** fromState → {@code Set<reachable toStates>} — O(1) status-to-status guard */
    private static final Map<RideStatus, Set<RideStatus>> STATUS_INDEX;

    static {
        EVENT_INDEX = TRANSITIONS.stream()
                .collect(Collectors.toMap(
                        t -> eventKey(t.from(), t.event()),
                        t -> t
                ));

        STATUS_INDEX = new EnumMap<>(RideStatus.class);
        for (RideTransition t : TRANSITIONS) {
            if (t.from() != null) {
                STATUS_INDEX
                        .computeIfAbsent(t.from(), k -> new HashSet<>())
                        .add(t.to());
            }
        }
    }

    private static String eventKey(RideStatus from, String event) {
        return (from == null ? "INITIAL" : from.name()) + ":" + event;
    }

    // ── Event-driven API ─────────────────────────────────────────────────────

    /**
     * Returns the next status after applying {@code eventName} to {@code from}.
     * Throws {@link IllegalStateException} if the (from, event) pair is not in the table.
     */
    public RideStatus transition(RideStatus from, String eventName) {
        RideTransition t = EVENT_INDEX.get(eventKey(from, eventName));
        if (t == null) {
            throw new IllegalStateException(
                    "No transition defined: " + from + " + event=" + eventName);
        }
        return t.to();
    }

    /**
     * Safe variant — returns empty instead of throwing on unknown transitions.
     * Used by lifecycle logging so a missing entry does not break persistence.
     */
    public Optional<RideStatus> safeTransition(RideStatus from, String eventName) {
        return Optional.ofNullable(EVENT_INDEX.get(eventKey(from, eventName)))
                .map(RideTransition::to);
    }

    /**
     * All valid event names that can fire from the given state.
     */
    public Set<String> validEventsFrom(RideStatus from) {
        return TRANSITIONS.stream()
                .filter(t -> Objects.equals(t.from(), from))
                .map(RideTransition::event)
                .collect(Collectors.toUnmodifiableSet());
    }

    // ── Status-to-status API ─────────────────────────────────────────────────

    /**
     * Throws {@link BookingException} if no event in the table can move
     * {@code current} directly to {@code target}.
     * Called by services before writing status changes to the database.
     */
    public void validate(RideStatus current, RideStatus target) {
        if (!isAllowed(current, target)) {
            throw new BookingException(
                    "Cannot transition ride from " + current.name() + " to " + target.name());
        }
    }

    /**
     * Returns true if ANY event in the table can move {@code current} to {@code target}.
     */
    public boolean isAllowed(RideStatus current, RideStatus target) {
        return STATUS_INDEX.getOrDefault(current, Set.of()).contains(target);
    }
}
