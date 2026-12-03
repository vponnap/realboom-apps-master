package com.rider.paymentservice.driver.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.paymentservice.client.RideSplitClient;
import com.rider.paymentservice.client.dto.RideSplitResponse;
import com.rider.paymentservice.config.DriverSplitRetryProperties;
import com.rider.paymentservice.security.TenantAccess;
import com.rider.paymentservice.config.MoneyProperties;
import com.rider.paymentservice.shared.money.AmountCurrency;
import com.rider.paymentservice.driver.model.DriverPayment;
import com.rider.paymentservice.driver.model.DriverSplitStatus;
import com.rider.paymentservice.driver.repository.DriverPaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Records a driver's earnings for a captured ride payment. The platform fee and the driver's net are the ride's own fare split,
 * decided once by the central commission plan and served by Rider_RideService ({@code GET /api/v1/internal/rides/{rideId}/split});
 * this service never computes a commission itself (docs/FRANCHISE_PLAN.md, step 10). When the split is not available yet the
 * record is written with an empty fee and net as {@link DriverSplitStatus#PENDING_SPLIT}, and {@link #completePendingSplits()}
 * fills it in later. Driven by the Payment state machine reaching CAPTURED.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DriverEarningsService {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final int MONEY_SCALE = 2;

    private final DriverPaymentRepository driverPaymentRepository;
    private final RideSplitClient rideSplitClient;
    private final MoneyProperties moneyProperties;
    private final DriverSplitRetryProperties retryProperties;
    private final Clock clock;

    /** Outcome of asking Ride for a ride's split. */
    private record SplitLookup(DriverSplitStatus status, RideSplitResponse split) {
    }

    /**
     * Idempotent: if earnings were already recorded for this ride, returns the existing record. Every amount of the record is in
     * {@code currency}, the captured payment's (the deployment's {@code app.payment.currency} when it has none). Never fails the
     * capture: without the ride's split the record is saved as PENDING_SPLIT.
     */
    public DriverPayment computeEarnings(String driverId, String rideId, BigDecimal grossAmount, String currency) {
        Optional<DriverPayment> existing = driverPaymentRepository.findByRideId(rideId);
        if (existing.isPresent()) {
            log.info("Driver earnings already computed for ride {} — skipping recomputation", rideId);
            return existing.get();
        }

        String tenantId = TenantAccess.stamp();
        String code = AmountCurrency.of(grossAmount, currency, moneyProperties.getCurrency());
        DriverPayment payment = DriverPayment.builder()
                .tenantId(tenantId)
                .id(UUID.randomUUID().toString())
                .driverId(driverId)
                .rideId(rideId)
                .amount(grossAmount)
                .amountCurrency(code)
                .createdAt(LocalDateTime.now(clock))
                .build();
        apply(payment, lookUp(rideId, tenantId, grossAmount));

        DriverPayment saved = driverPaymentRepository.save(payment);
        log.info("Recorded driver earnings for ride {}: gross={} split={} fee={} net={}",
                rideId, grossAmount, saved.getSplitStatus(), saved.getPlatformFee(), saved.getNetAmount());
        return saved;
    }

    /**
     * Asks Ride again for the split of records still PENDING_SPLIT (oldest first, within {@code app.driver-split.window}). A Ride
     * outage ends the run; any other failure leaves that record for the next run.
     *
     * @return how many records got their split
     */
    public int completePendingSplits() {
        List<DriverPayment> pending = driverPaymentRepository.findPendingSplit(
                LocalDateTime.now(clock).minus(retryProperties.getWindow()), retryProperties.getBatchSize());
        int completed = 0;
        for (DriverPayment payment : pending) {
            if (payment.getRideId() == null) {
                continue;
            }
            SplitLookup lookup;
            try {
                lookup = ask(payment.getRideId(), payment.getTenantId(), payment.getAmount());
            } catch (DownstreamUnavailableException e) {
                log.warn("Ride service unavailable; {} driver payment(s) keep waiting for their fare split: {}",
                        pending.size() - completed, e.getMessage());
                return completed;
            } catch (RuntimeException e) {
                log.debug("Fare split of ride {} still unavailable: {}", payment.getRideId(), e.getMessage());
                continue;
            }
            if (lookup.status() == DriverSplitStatus.PENDING_SPLIT) {
                continue;
            }
            apply(payment, lookup);
            driverPaymentRepository.save(payment);
            if (lookup.status() == DriverSplitStatus.SPLIT) {
                completed++;
            }
        }
        if (pending.size() > completed) {
            log.info("{} driver payment(s) still wait for their ride's fare split", pending.size() - completed);
        }
        return completed;
    }

    /** The record's fee and net from the lookup: the ride's split, or empty with the reason. */
    private void apply(DriverPayment payment, SplitLookup lookup) {
        payment.setSplitStatus(lookup.status());
        if (lookup.status() != DriverSplitStatus.SPLIT) {
            payment.setPlatformFeePercent(null);
            payment.setPlatformFee(null);
            payment.setPlatformFeeCurrency(null);
            payment.setNetAmount(null);
            payment.setNetAmountCurrency(null);
            return;
        }
        BigDecimal gross = payment.getAmount();
        BigDecimal platformFee = lookup.split().platformFee().value().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal netAmount = gross.setScale(MONEY_SCALE, RoundingMode.HALF_UP).subtract(platformFee);
        String code = payment.getAmountCurrency();
        payment.setPlatformFeePercent(gross.signum() == 0 ? BigDecimal.ZERO
                : platformFee.multiply(ONE_HUNDRED).divide(gross, MONEY_SCALE, RoundingMode.HALF_UP));
        payment.setPlatformFee(platformFee);
        payment.setPlatformFeeCurrency(AmountCurrency.of(platformFee, code));
        payment.setNetAmount(netAmount);
        payment.setNetAmountCurrency(AmountCurrency.of(netAmount, code));
    }

    /** {@link #ask} for the capture path: any failure means "pending", it never fails the capture. */
    private SplitLookup lookUp(String rideId, String tenantId, BigDecimal grossAmount) {
        if (rideId == null) {
            log.warn("Captured ride payment has no ride id; its driver payment waits for a person (no fare split to read)");
            return new SplitLookup(DriverSplitStatus.PENDING_SPLIT, null);
        }
        try {
            return ask(rideId, tenantId, grossAmount);
        } catch (RuntimeException e) {
            log.warn("Fare split of ride {} unavailable ({}); its driver payment is recorded as pending", rideId, e.getMessage());
            return new SplitLookup(DriverSplitStatus.PENDING_SPLIT, null);
        }
    }

    /**
     * The ride's split when Ride answers one for the same fare; PENDING_SPLIT when it has none yet; SPLIT_MISMATCH when it is for
     * another fare or currency.
     *
     * @throws RuntimeException when Ride cannot answer (outage, 409 while the split cannot be decided)
     */
    private SplitLookup ask(String rideId, String tenantId, BigDecimal grossAmount) {
        Optional<RideSplitResponse> split = rideSplitClient.splitOf(rideId, tenantId)
                .filter(s -> s.platformFee() != null && s.fare() != null);
        if (split.isEmpty()) {
            log.warn("Ride {} has no fare split yet; its driver payment stays pending", rideId);
            return new SplitLookup(DriverSplitStatus.PENDING_SPLIT, null);
        }
        if (split.get().fare().value().compareTo(grossAmount) != 0
                || !split.get().fare().code().equalsIgnoreCase(split.get().platformFee().code())) {
            log.error("Ride {} split is for fare {} but {} was captured; its driver payment needs a person to check it",
                    rideId, split.get().fare(), grossAmount);
            return new SplitLookup(DriverSplitStatus.SPLIT_MISMATCH, null);
        }
        return new SplitLookup(DriverSplitStatus.SPLIT, split.get());
    }

    public List<DriverPayment> getEarnings(String driverId) {
        return driverPaymentRepository.findByDriverIdOrderByCreatedAtDesc(driverId).stream()
                .filter(row -> TenantAccess.canSee(row.getTenantId())).toList();
    }

    public List<DriverPayment> getEarningsForRide(String driverId, String rideId) {
        return driverPaymentRepository.findByDriverIdAndRideId(driverId, rideId).stream()
                .filter(row -> TenantAccess.canSee(row.getTenantId())).toList();
    }

}
