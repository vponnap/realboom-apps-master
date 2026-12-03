package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.SaleLedgerClient;
import com.rider.rideservice.client.OperatorClientConstants;
import com.rider.rideservice.client.dto.SaleLedgerDtos.Payment;
import com.rider.rideservice.client.dto.SaleLedgerDtos.PostingRequest;
import com.rider.rideservice.config.RideWalletProperties;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.RideEventConstants;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.model.DirectCollection;
import com.rider.rideservice.model.RideConstants;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.operator.OperatorType;
import com.rider.rideservice.repository.RideRequestRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import com.rider.rideservice.time.SaleDayResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Books every finished ride's sale to the commission ledger in Rider_FranchiseService, company-run or franchise
 * (docs/OPERATING_MODEL_DESIGN.md, section 6). The ride row is the work queue: a ride with an operator and a fixed split but no
 * {@code salePostedAt} is waiting. Each sale goes under its stable sale id ({@code ride-completed:<rideId>}), which the ledger
 * stores once, so a crash between the booking and {@link RideRequestRepository#markSalePosted} only repeats a harmless call.
 * The driver's share is booked to the driver (PROVIDER); no money moves here (the ledger is in shadow mode for rides).
 */
@Service
@Slf4j
public class RideSaleLedgerService {

    private final RideRequestRepository rides;
    private final SaleLedgerClient ledger;
    private final RideSaleLedgerProperties properties;
    private final RideWalletProperties walletProperties;
    private final Clock clock;
    private final SaleDayResolver saleDays;

    /** A service that dates a sale on the ride's wall-clock day (no organization time zone). */
    public RideSaleLedgerService(RideRequestRepository rides, SaleLedgerClient ledger, RideSaleLedgerProperties properties,
                                 RideWalletProperties walletProperties, Clock clock) {
        this(rides, ledger, properties, walletProperties, clock, SaleDayResolver.wallClock(clock));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RideSaleLedgerService(RideRequestRepository rides, SaleLedgerClient ledger, RideSaleLedgerProperties properties,
                                 RideWalletProperties walletProperties, Clock clock, SaleDayResolver saleDays) {
        this.rides = rides;
        this.ledger = ledger;
        this.properties = properties;
        this.walletProperties = walletProperties;
        this.clock = clock;
        this.saleDays = saleDays;
    }

    /**
     * One run, oldest first. A franchise-service outage ends the run (the ride that met it backs off); a refused sale (no plan in
     * force, or a franchise plan for a company-run sale) backs off and is tried again later, so a plan created afterwards still
     * books it.
     *
     * @return how many sales were booked
     */
    public int postDueSales() {
        if (!properties.isEnabled()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<RideRequestEntity> due = rides.findSalesDueForLedger(now.minus(properties.getWindow()), now, properties.getBatchSize());
        int booked = 0;
        for (RideRequestEntity ride : due) {
            if (properties.isSalesJournal() && !readyForSaleJournal(ride)) {
                // a wallet ride is booked by its settlement; any other ride only once it is paid
                backOff(ride, now);
                continue;
            }
            try {
                SaleLedgerClient.Outcome outcome = ledger.post(postingOf(ride));
                if (outcome == SaleLedgerClient.Outcome.BOOKED) {
                    rides.markSalePosted(ride.getId(), now);
                    booked++;
                } else if (outcome == SaleLedgerClient.Outcome.NOT_BOOKED) {
                    // the sale journal did not book the paid sale (switched off in the franchise service?): retry later
                    warnNotBookedOnce(ride.getId(), ride.getSalePostAttempts());
                    backOff(ride, now);
                } else {
                    log.warn("Commission ledger refused the sale of ride {} ({}; no ride plan in force for organization {}?)",
                            ride.getId(), outcome, ride.getTenantId());
                    backOff(ride, now);
                }
            } catch (DownstreamUnavailableException e) {
                log.warn("Franchise service unavailable; ride sales wait for the ledger: {}", e.getMessage());
                backOff(ride, now);
                return booked;
            } catch (RuntimeException e) {
                log.error("Booking the sale of ride {} failed; it will be retried: {}", ride.getId(), e.getMessage());
                backOff(ride, now);
            }
        }
        return booked;
    }

    /** True when a wallet ride is paid through the one sale journal (the switch is on and the ride has an operator). */
    public boolean settlesWalletRides(RideRequestEntity ride) {
        return properties.isSalesJournal() && ride.getOperatorType() != null;
    }

    /**
     * Pays a wallet ride through the one sale journal: the franchise service books the ride's every share as one Wallet journal
     * that takes the fare from the rider's wallet. The ride is then booked to the ledger too, so the background run leaves it.
     *
     * @throws DownstreamUnavailableException when the franchise service cannot answer
     */
    public SaleLedgerClient.Outcome payWalletRide(RideRequestEntity ride) {
        SaleLedgerClient.Outcome outcome = ledger.post(postingOf(ride));
        if (outcome == SaleLedgerClient.Outcome.BOOKED) {
            rides.markSalePosted(ride.getId(), LocalDateTime.now(clock));
        }
        return outcome;
    }

    /** The ride as a sale: its fare as split (in the currency the ride is recorded in), its operator, its day (wall-clock day it was booked), its driver, its rider (whose attributed agent and referrer the franchise service fills in) and, with the sale journal, how it was paid. */
    PostingRequest postingOf(RideRequestEntity ride) {
        BigDecimal fee = ride.getPlatformFee() == null ? BigDecimal.ZERO : ride.getPlatformFee();
        String franchiseId = OperatorType.FRANCHISE.name().equals(ride.getOperatorType()) ? ride.getOperatorId() : null;
        // The day it was booked in the organization's zone: the day Rider_FranchiseService dates a new franchise's plans in.
        LocalDate day = saleDays.saleDay(ride.getTenantId(), ride.getCreatedAt());
        return PostingRequest.of(ride.getTenantId(), franchiseId, RideEventConstants.RIDE_COMPLETED_SALE_PREFIX + ride.getId(),
                RideSettlementConstants.SALE_EVENT_TYPE, walletProperties.getAppCode(),
                Money.of(fee.add(ride.getDriverShare()), ride.currency(properties.getCurrency())), day, ride.getDriverId(), ride.getCityCode(),
                properties.isSalesJournal() ? paymentOf(ride) : null, ride.getCustomerId());
    }

    /**
     * How the ride was paid: from the rider's wallet; directly to the driver (CASH source, kept by the driver) with the channel the
     * driver confirmed ({@code CASH} or {@code UPI}); otherwise through the gateway. A cash ride confirmed before the channel was
     * stored is a CASH collection; a UPI ride with no confirmed channel was paid through the gateway (the meaning of UPI before
     * direct collection, docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D12).
     */
    static Payment paymentOf(RideRequestEntity ride) {
        if (RideConstants.PAYMENT_METHOD_WALLET.equalsIgnoreCase(ride.getPaymentMethod())) {
            return new Payment(OperatorClientConstants.PAYMENT_WALLET, ride.getCustomerId());
        }
        CashCollectionChannel channel = DirectCollection.channelOf(ride.getCollectionChannel());
        if (channel != null) {
            return new Payment(OperatorClientConstants.PAYMENT_CASH, null, channel.name());
        }
        if (RideConstants.PAYMENT_METHOD_CASH.equalsIgnoreCase(ride.getPaymentMethod())) {
            return new Payment(OperatorClientConstants.PAYMENT_CASH, null, CashCollectionChannel.CASH.name());
        }
        return new Payment(OperatorClientConstants.PAYMENT_GATEWAY, null);
    }

    /** With the sale journal, a wallet ride is booked by its settlement, and any other ride only once its payment is complete. */
    private static boolean readyForSaleJournal(RideRequestEntity ride) {
        if (RideConstants.PAYMENT_METHOD_WALLET.equalsIgnoreCase(ride.getPaymentMethod())) {
            return false;
        }
        return ride.getStatus() == RideStatus.PAYMENT_COMPLETED || ride.getStatus() == RideStatus.CLOSED;
    }

    /**
     * Warns that a paid ride's sale was not booked as a Wallet journal, once per ride: on its first attempt only ({@code attempts}
     * is the ride's stored failure count), later attempts log at debug, so a franchise service with the journal off does not flood
     * the log while the rides wait.
     */
    static void warnNotBookedOnce(String rideId, Integer attempts) {
        if (attempts == null || attempts == 0) {
            log.warn("Sale journal did not book ride {} (franchise.sales-journal off in Rider_FranchiseService?); the ride stays "
                    + "unpaid and is retried with backoff", rideId);
        } else {
            log.debug("Sale journal still did not book ride {} (attempt {})", rideId, attempts + 1);
        }
    }

    /** Never fails the run: a ride whose backoff could not be stored is simply due again next run. */
    private void backOff(RideRequestEntity ride, LocalDateTime now) {
        try {
            int failures = ride.getSalePostAttempts() == null ? 0 : ride.getSalePostAttempts();
            rides.deferSalePost(ride.getId(), now.plus(SettlementBackoff.delay(failures, properties.getRetryBase(), properties.getRetryMax())));
        } catch (RuntimeException e) {
            log.warn("Could not store the ledger backoff of ride {}: {}", ride.getId(), e.getMessage());
        }
    }
}
