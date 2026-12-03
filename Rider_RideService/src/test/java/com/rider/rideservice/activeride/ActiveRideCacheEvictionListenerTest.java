package com.rider.rideservice.activeride;

import com.rider.rideservice.events.RideLifecycleEvent;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ActiveRideCacheEvictionListenerTest {

    private final ActiveRideLookupService lookup = mock(ActiveRideLookupService.class);
    private final ActiveRideCacheEvictionListener listener = new ActiveRideCacheEvictionListener(lookup);

    @Test
    void reassignmentEvictsTheRideAndBothDrivers() {
        listener.onLifecycleEvent(RideLifecycleEvent.builder().rideId("r1")
                .metadata(Map.of("driverId", "new", "previousDriverId", "old", "reason", "x")).build());

        verify(lookup).evict("r1", Arrays.asList(null, "new", "old"));
    }

    @Test
    void eventDriverAndBlankMetadataAreHandled() {
        listener.onLifecycleEvent(RideLifecycleEvent.builder().rideId("r2").driverId("d1")
                .metadata(Map.of("driverId", " ")).build());
        listener.onLifecycleEvent(RideLifecycleEvent.builder().rideId("r3").build());

        verify(lookup).evict("r2", Arrays.asList("d1"));
        verify(lookup).evict("r3", Arrays.asList((String) null));
    }

    @Test
    void runsAfterCommitAndWithoutATransaction() throws Exception {
        TransactionalEventListener annotation = ActiveRideCacheEvictionListener.class
                .getMethod("onLifecycleEvent", RideLifecycleEvent.class).getAnnotation(TransactionalEventListener.class);

        assertThat(annotation.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(annotation.fallbackExecution()).isTrue();
    }
}
