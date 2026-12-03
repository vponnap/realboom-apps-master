package com.rider.rideservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.events.DurableEventOutbox;
import com.rider.rideservice.events.KafkaEventBusPublisher;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.websocket.RideEventPublisher;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.rider.rideservice.service.TripTestFixture.CUSTOMER;
import static com.rider.rideservice.service.TripTestFixture.DRIVER;
import static com.rider.rideservice.service.TripTestFixture.DROP_LAT;
import static com.rider.rideservice.service.TripTestFixture.DROP_LNG;
import static com.rider.rideservice.service.TripTestFixture.NOW;
import static com.rider.rideservice.service.TripTestFixture.RIDE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The loser of a concurrent decision publishes nothing: an early-drop answer or a completion whose transaction fails to
 * commit (optimistic-lock conflict with the winner) relays no WebSocket frame and leaves no NMS push behind. Uses the
 * real publishing chain: {@link WebSocketRelayPublisher} (frames relayed after commit) and {@link NmsServiceClient} over
 * {@link KafkaEventBusPublisher} (pushes are outbox rows of the same transaction; the outbox stand-in below only
 * "delivers" a row once that transaction commits, as the database does).
 */
class TripCommitBoundPublishingTest {

    /** A transaction manager whose commit either succeeds or fails like a lost optimistic-lock race. */
    static final class ScriptedTransactionManager extends AbstractPlatformTransactionManager {
        boolean loseTheRace;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            if (loseTheRace) {
                throw new ObjectOptimisticLockingFailureException("RideRequestEntity", RIDE_ID);
            }
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }

    private TripTestFixture f;
    private StringRedisTemplate redis;
    private final List<String> deliveredPushes = new ArrayList<>();
    private final List<Boolean> pushWrittenInsideTheTransaction = new ArrayList<>();
    private final ScriptedTransactionManager tm = new ScriptedTransactionManager();
    private EarlyDropService earlyDrop;
    private DriverTripService driverTrip;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        redis = mock(StringRedisTemplate.class);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        RideEventPublisher frames = new RideEventPublisher(new WebSocketRelayPublisher(redis, mapper));
        DurableEventOutbox outbox = mock(DurableEventOutbox.class);
        doAnswer(inv -> {
            String row = inv.getArgument(3);
            boolean inTx = TransactionSynchronizationManager.isActualTransactionActive();
            pushWrittenInsideTheTransaction.add(inTx);
            if (inTx) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        deliveredPushes.add(row);
                    }
                });
            } else {
                deliveredPushes.add(row);
            }
            return null;
        }).when(outbox).enqueue(anyString(), anyString(), anyString(), anyString());
        NmsServiceClient nms = new NmsServiceClient(new KafkaEventBusPublisher(outbox, mapper), "notifications");
        RideService rideService = new RideService(f.repo, f.tripHistory, f.stateMachine, f.logger, f.lock, frames,
                f.pricing, mock(DispatchServiceClient.class), f.location, nms, f.settings,
                mock(com.rider.rideservice.events.EventBusPublisher.class));
        earlyDrop = new EarlyDropService(rideService, f.repo, f.stateMachine, f.lock, f.logger, frames, nms,
                f.settings, f.positionResolver, f.clock, tm, f.fareResolver);
        driverTrip = new DriverTripService(rideService, f.stateMachine, f.positionResolver, f.settings, f.logger,
                f.fareResolver, f.waitingRates, new RideDisputes(rideService, frames));
    }

    private void earlyDropWaiting() {
        f.ride(RideStatus.RIDE_STARTED);
        earlyDrop.request(RIDE_ID, DRIVER, null);
        // forget what the (committed) request itself published
        org.mockito.Mockito.clearInvocations(redis);
        deliveredPushes.clear();
        pushWrittenInsideTheTransaction.clear();
    }

    @Test
    void theWinnerPublishesAfterCommit_framesAndPushes() {
        earlyDropWaiting();

        earlyDrop.accept(RIDE_ID, CUSTOMER);

        verify(redis, org.mockito.Mockito.atLeastOnce()).convertAndSend(anyString(), anyString());
        assertThat(deliveredPushes).isNotEmpty();
        assertThat(pushWrittenInsideTheTransaction).isNotEmpty().allMatch(Boolean::booleanValue);
    }

    @Test
    void anAcceptThatLosesTheRace_publishesNoFrameAndNoPush() {
        earlyDropWaiting();
        tm.loseTheRace = true;

        assertThatThrownBy(() -> earlyDrop.accept(RIDE_ID, CUSTOMER)).isInstanceOf(OptimisticLockingFailureException.class);

        verify(redis, never()).convertAndSend(anyString(), anyString());
        assertThat(deliveredPushes).isEmpty();
        // the pushes were written, but only as rows of the transaction that rolled back
        assertThat(pushWrittenInsideTheTransaction).isNotEmpty().allMatch(Boolean::booleanValue);
    }

    @Test
    void aDeclineThatLosesTheRace_publishesNoFrameAndNoPush() {
        earlyDropWaiting();
        tm.loseTheRace = true;

        assertThatThrownBy(() -> earlyDrop.decline(RIDE_ID, CUSTOMER)).isInstanceOf(OptimisticLockingFailureException.class);

        verify(redis, never()).convertAndSend(anyString(), anyString());
        assertThat(deliveredPushes).isEmpty();
    }

    @Test
    void aTimeoutThatLosesTheRace_publishesNothing_andIsSkipped() {
        earlyDropWaiting();
        tm.loseTheRace = true;
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(f.current()));
        f.clock.set(NOW.plusSeconds(120));

        assertThat(earlyDrop.applyTimeouts()).isZero();

        verify(redis, never()).convertAndSend(anyString(), anyString());
        assertThat(deliveredPushes).isEmpty();
    }

    @Test
    void aCompletionThatLosesTheRace_publishesNoFrameAndNoPush() {
        f.ride(RideStatus.RIDE_STARTED);
        tm.loseTheRace = true;
        TransactionTemplate tx = new TransactionTemplate(tm);

        assertThatThrownBy(() -> tx.execute(status -> driverTrip.completeRide(RIDE_ID, null, DRIVER,
                new com.rider.rideservice.trip.dto.LocationFixRequest(DROP_LAT, DROP_LNG, 5.0, NOW.toString(), null, null))))
                .isInstanceOf(OptimisticLockingFailureException.class);

        verify(redis, never()).convertAndSend(anyString(), anyString());
        assertThat(deliveredPushes).isEmpty();
    }
}
