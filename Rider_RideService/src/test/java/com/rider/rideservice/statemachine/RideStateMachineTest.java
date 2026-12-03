package com.rider.rideservice.statemachine;

import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.exception.BookingException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RideStateMachineTest {

    private final RideStateMachine stateMachine = new RideStateMachine();

    @Test
    void happyPathTransitionsAreAllowed() {
        assertEquals(RideStatus.CREATED, stateMachine.transition(null, "ride_created"));
        assertEquals(RideStatus.SEARCHING, stateMachine.transition(RideStatus.CREATED, "search_started"));
        assertEquals(RideStatus.DRIVER_ASSIGNED, stateMachine.transition(RideStatus.SEARCHING, "driver_assigned"));
        assertEquals(RideStatus.DRIVER_ACCEPTED, stateMachine.transition(RideStatus.DRIVER_ASSIGNED, "driver_accepted"));
        assertEquals(RideStatus.DRIVER_ARRIVING, stateMachine.transition(RideStatus.DRIVER_ACCEPTED, "driver_arriving"));
        assertEquals(RideStatus.DRIVER_AT_PICKUP, stateMachine.transition(RideStatus.DRIVER_ARRIVING, "driver_at_pickup"));
        assertEquals(RideStatus.RIDE_STARTED, stateMachine.transition(RideStatus.DRIVER_AT_PICKUP, "ride_started"));
        assertEquals(RideStatus.RIDE_COMPLETED, stateMachine.transition(RideStatus.RIDE_STARTED, "ride_completed"));
        assertEquals(RideStatus.PAYMENT_PENDING, stateMachine.transition(RideStatus.RIDE_COMPLETED, "payment_pending"));
        assertEquals(RideStatus.PAYMENT_COMPLETED, stateMachine.transition(RideStatus.PAYMENT_PENDING, "payment_completed"));
        assertEquals(RideStatus.CLOSED, stateMachine.transition(RideStatus.PAYMENT_COMPLETED, "closed"));
    }

    @Test
    void earlyDrop_goesBetweenTripAndCompletion_andCanBeCancelled() {
        assertEquals(RideStatus.EARLY_DROP_REQUESTED, stateMachine.transition(RideStatus.RIDE_STARTED, "early_drop_requested"));
        assertEquals(RideStatus.RIDE_COMPLETED, stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_accepted"));
        assertEquals(RideStatus.RIDE_COMPLETED, stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_auto_accepted"));
        assertEquals(RideStatus.RIDE_STARTED, stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_declined"));
        assertEquals(RideStatus.RIDE_STARTED, stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_auto_declined"));
        for (String cancel : new String[]{"cancelled_by_rider", "cancelled_by_driver", "cancelled_by_system"}) {
            assertEquals(RideStatus.CANCELLED, stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, cancel));
        }
        // a second request while one waits, a plain completion from it, or an answer after the decision: none exist
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, "early_drop_requested"));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(RideStatus.EARLY_DROP_REQUESTED, "ride_completed"));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(RideStatus.RIDE_STARTED, "early_drop_accepted"));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(RideStatus.RIDE_COMPLETED, "early_drop_declined"));
    }

    @Test
    void illegalTransitionEventIsRejected() {
        // A ride already RIDE_STARTED cannot receive a "driver_assigned" event —
        // that event is only ever defined from SEARCHING.
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(RideStatus.RIDE_STARTED, "driver_assigned"));
    }

    @Test
    void illegalStatusToStatusJumpIsRejected() {
        // RIDE_STARTED -> DRIVER_ASSIGNED is not reachable by any single event.
        assertFalse(stateMachine.isAllowed(RideStatus.RIDE_STARTED, RideStatus.DRIVER_ASSIGNED));
        assertThrows(BookingException.class,
                () -> stateMachine.validate(RideStatus.RIDE_STARTED, RideStatus.DRIVER_ASSIGNED));
    }

    @Test
    void cancellationAllowedFromEarlyStatesOnly() {
        assertTrue(stateMachine.isAllowed(RideStatus.SEARCHING, RideStatus.CANCELLED));
        assertTrue(stateMachine.isAllowed(RideStatus.DRIVER_ASSIGNED, RideStatus.CANCELLED));
        assertTrue(stateMachine.isAllowed(RideStatus.DRIVER_ARRIVING, RideStatus.CANCELLED));
        // Once the trip has actually started, cancellation is not a defined event.
        assertFalse(stateMachine.isAllowed(RideStatus.RIDE_STARTED, RideStatus.CANCELLED));
    }

    @Test
    void safeTransitionReturnsEmptyForUnknownEvent() {
        assertTrue(stateMachine.safeTransition(RideStatus.RIDE_STARTED, "no_such_event").isEmpty());
    }

    @Test
    void driverAndSystemCancellationAreDefinedFromEveryPreTripState() {
        for (RideStatus from : new RideStatus[]{RideStatus.CREATED, RideStatus.SEARCHING, RideStatus.DRIVER_ASSIGNED,
                RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING, RideStatus.DRIVER_AT_PICKUP}) {
            assertEquals(RideStatus.CANCELLED, stateMachine.transition(from, "cancelled_by_rider"));
            assertEquals(RideStatus.CANCELLED, stateMachine.transition(from, "cancelled_by_driver"));
            assertEquals(RideStatus.CANCELLED, stateMachine.transition(from, "cancelled_by_system"));
        }
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(RideStatus.RIDE_STARTED, "cancelled_by_driver"));
    }
}
