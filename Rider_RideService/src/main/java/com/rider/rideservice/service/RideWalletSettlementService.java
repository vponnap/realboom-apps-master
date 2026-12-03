package com.rider.rideservice.service;

import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.WalletRejectedException;
import com.rider.rideservice.client.WalletServiceClient;
import com.rider.rideservice.client.dto.WalletRideSettlementRequest;
import com.rider.rideservice.config.RideWalletProperties;
import com.rider.rideservice.dto.PaymentResultRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideConstants;
import com.rider.rideservice.repository.RideRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Pays finished wallet rides. The ride's own row is the work queue: a wallet ride waiting in PAYMENT_PENDING has not
 * been settled, so a wallet outage only delays payment and nothing can be lost. No call is made inside a transaction,
 * and the wallet's idempotency key makes a repeat (a crash between the journal and the ride update) harmless.
 *
 * <ul>
 *   <li>Settled: the fare moves from the rider's wallet to the driver's wallet and the platform's revenue in one
 *       journal, and the ride is closed like any paid ride.</li>
 *   <li>Refused for good (for example not enough credits): the ride moves to PAYMENT_FAILED and nobody is paid.</li>
 *   <li>With the sale journal, only a {@code SALE_BOOKED} answer settles the ride; {@code SALES_JOURNAL_DISABLED} or any
 *       other answer leaves it PAYMENT_PENDING (warned once per ride) and it is retried with backoff.</li>
 *   <li>Anything else: the ride stays waiting and the next run tries again.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RideWalletSettlementService {

    private final RideRequestRepository rides;
    private final WalletServiceClient wallet;
    private final RideService rideService;
    private final RideWalletProperties properties;
    private final Clock clock;
    private final RideSplitService splits;
    private final RideSaleLedgerService sales;

    /**
     * One run; each ride stands alone, except that a wallet outage ends the run. A ride that could not be settled backs
     * off, so rides that keep failing leave the front of the queue to newer ones. That includes the ride that ran into
     * an outage: otherwise one ride that always times out would end every run before anything behind it is tried.
     */
    public void settlePendingRides() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<RideRequestEntity> pending = rides.findWalletRidesDueForSettlement(
                now.minus(properties.getSettlementWindow()), clock.instant().minus(properties.getSettlementWindow()),
                now, properties.getBatchSize());
        Instant stopAfter = clock.instant().plus(properties.getSettlementRunBudget());
        for (RideRequestEntity ride : pending) {
            if (clock.instant().isAfter(stopAfter)) {
                log.info("Wallet settlement run reached its time budget; the remaining rides wait for the next run");
                return;
            }
            try {
                settle(ride);
            } catch (DownstreamUnavailableException e) {
                log.warn("Wallet or franchise service unavailable; {} ride(s) stay waiting for settlement: {}", pending.size(), e.getMessage());
                backOff(ride, now);
                return;
            } catch (RuntimeException e) {
                log.error("Settling wallet ride {} failed; it will be retried: {}", ride.getId(), e.getMessage());
                backOff(ride, now);
            }
        }
    }

    /** Never fails the run: a ride whose backoff could not be stored is simply due again on the next run. */
    private void backOff(RideRequestEntity ride, LocalDateTime now) {
        try {
            int failures = ride.getSettlementAttempts() == null ? 0 : ride.getSettlementAttempts();
            rides.deferSettlement(ride.getId(), now.plus(SettlementBackoff.delay(failures,
                    properties.getSettlementRetryBase(), properties.getSettlementRetryMax())));
        } catch (RuntimeException e) {
            log.warn("Could not store the settlement backoff of wallet ride {}: {}", ride.getId(), e.getMessage());
        }
    }

    private void settle(RideRequestEntity ride) {
        String rideId = ride.getId();
        String paymentId = RideConstants.WALLET_PAYMENT_ID_PREFIX + rideId;
        BigDecimal fare = ride.getFinalFare() != null ? ride.getFinalFare() : ride.getEstimatedFare();
        if (fare == null) {
            // Never settle "no amount" as paid: the ride waits (backing off) until an administrator sets its fare.
            throw TripFareResolver.noFareToCollect();
        }
        if (fare.signum() <= 0) {
            // nothing to move: a ride with no charge is simply paid
            complete(rideId, paymentId, ride.money(fare));
            return;
        }
        // the split is fixed once and stored on the ride, so a retry, Payment's record and the driver's earnings all agree
        RideFareSplit split = splits.splitOf(ride);
        if (sales.settlesWalletRides(ride)) {
            // one Wallet journal with every party's share pays the ride (docs/OPERATING_MODEL_DESIGN.md, section 6)
            ride.setPlatformFee(split.platformFee());
            ride.setDriverShare(split.driverShare());
            switch (sales.payWalletRide(ride)) {
                case BOOKED -> complete(rideId, paymentId, ride.money(split.fare()));
                case SALE_REFUSED -> {
                    log.warn("Wallet refused ride {} for good; marking the payment as failed.", rideId);
                    rideService.applyPaymentResult(rideId, new PaymentResultRequest(RideConstants.PAYMENT_RESULT_FAILED, paymentId, null));
                }
                case REFUSED -> throw new IllegalStateException(RideSettlementConstants.NO_PLAN_MESSAGE + rideId);
                case NOT_BOOKED -> {
                    // No Wallet journal charged the rider (sales journal off in the franchise service, or an unknown answer):
                    // never complete the ride as paid; it stays PAYMENT_PENDING and is tried again with the usual backoff.
                    RideSaleLedgerService.warnNotBookedOnce(rideId, ride.getSettlementAttempts());
                    backOff(ride, LocalDateTime.now(clock));
                }
            }
            return;
        }
        try {
            wallet.settleRide(ride.getTenantId(), new WalletRideSettlementRequest(ride.getCustomerId(), ride.getDriverId(),
                    properties.getAppCode(), ride.money(split.fare()), ride.money(split.platformFee()),
                    RideSettlementConstants.REFERENCE_TYPE_RIDE, rideId, RideSettlementConstants.DESCRIPTION_PREFIX + rideId),
                    RideSettlementConstants.IDEMPOTENCY_KEY_PREFIX + rideId);
        } catch (WalletRejectedException e) {
            if (!RideSettlementConstants.FINAL_WALLET_ERRORS.contains(e.errorCode())) {
                throw e;
            }
            log.warn("Wallet refused ride {} with {}; marking the payment as failed.", rideId, e.errorCode());
            rideService.applyPaymentResult(rideId,
                    new PaymentResultRequest(RideConstants.PAYMENT_RESULT_FAILED, paymentId, null));
            return;
        }
        complete(rideId, paymentId, ride.money(split.fare()));
    }

    private void complete(String rideId, String paymentId, Money amount) {
        rideService.applyPaymentResult(rideId,
                new PaymentResultRequest(RideConstants.PAYMENT_RESULT_COMPLETED, paymentId, amount));
    }
}
