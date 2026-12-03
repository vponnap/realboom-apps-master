package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.PaymentServiceClient;
import com.rider.rideservice.client.dto.DirectCollectionRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Records every confirmed direct collection (a cash or UPI fare paid to the driver) in Rider_PaymentService as a CAPTURED payment
 * (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D13). The ride row is the work queue, as for the sale ledger: a paid ride with a
 * {@code collectionChannel} and no {@code collectionRecordedAt} is waiting, so a payment-service outage only delays the record and
 * nothing is lost. The payment service keeps one record per ride, so a crash between its answer and
 * {@link RideRequestRepository#markCollectionRecorded} only repeats a harmless call.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DirectCollectionRecorder {

    private final RideRequestRepository rides;
    private final PaymentServiceClient payments;
    private final DirectCollectionProperties properties;
    private final Clock clock;

    /**
     * One run, oldest first. A payment-service outage ends the run (the ride that met it backs off); a refused record backs off and
     * is tried again later.
     *
     * @return how many collections were recorded
     */
    public int recordDue() {
        if (!properties.isEnabled()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<RideRequestEntity> due = rides.findCollectionsDueForPayment(now.minus(properties.getWindow()), now,
                properties.getBatchSize());
        int recorded = 0;
        for (RideRequestEntity ride : due) {
            try {
                PaymentServiceClient.Outcome outcome = payments.recordDirectCollection(ride.getTenantId(), requestOf(ride));
                if (outcome == PaymentServiceClient.Outcome.RECORDED) {
                    rides.markCollectionRecorded(ride.getId(), now);
                    recorded++;
                } else {
                    log.warn("Payment service refused the direct collection of ride {} (organization {}); retried later",
                            ride.getId(), ride.getTenantId());
                    backOff(ride, now);
                }
            } catch (DownstreamUnavailableException e) {
                log.warn("Payment service unavailable; direct collections wait to be recorded: {}", e.getMessage());
                backOff(ride, now);
                return recorded;
            } catch (RuntimeException e) {
                log.error("Recording the direct collection of ride {} failed; it will be retried: {}", ride.getId(), e.getMessage());
                backOff(ride, now);
            }
        }
        return recorded;
    }

    /** The collection as the payment service records it: the fare charged, in the ride's currency, by the confirmed channel. */
    DirectCollectionRequest requestOf(RideRequestEntity ride) {
        BigDecimal amount = RideService.amountDue(ride);
        return new DirectCollectionRequest(ride.getId(), ride.getCustomerId(), ride.getDriverId(),
                Money.ofNullable(amount, ride.currency(properties.getCurrency())), ride.getCollectionChannel());
    }

    /** Never fails the run: a ride whose backoff could not be stored is simply due again next run. */
    private void backOff(RideRequestEntity ride, LocalDateTime now) {
        try {
            int failures = ride.getCollectionRecordAttempts() == null ? 0 : ride.getCollectionRecordAttempts();
            rides.deferCollectionRecord(ride.getId(),
                    now.plus(SettlementBackoff.delay(failures, properties.getRetryBase(), properties.getRetryMax())));
        } catch (RuntimeException e) {
            log.warn("Could not store the collection backoff of ride {}: {}", ride.getId(), e.getMessage());
        }
    }
}
