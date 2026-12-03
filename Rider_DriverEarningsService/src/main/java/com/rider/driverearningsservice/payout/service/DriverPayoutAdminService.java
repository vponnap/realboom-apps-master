package com.rider.driverearningsservice.payout.service;

import com.rider.driverearningsservice.client.WalletEarningsClient;
import com.rider.driverearningsservice.earnings.service.DriverEarningsProperties;
import com.rider.driverearningsservice.earnings.service.EarningsCalculator;
import com.rider.driverearningsservice.payout.PayoutConstants;
import com.rider.driverearningsservice.payout.dto.DriverPayoutResponse;
import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import com.rider.driverearningsservice.shared.money.Money;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import com.rider.driverearningsservice.shared.exception.ConflictException;
import com.rider.driverearningsservice.shared.exception.NotFoundException;


/**
 * Staff work on driver payout requests (privileges DRIVER_PAYOUT_LIST and DRIVER_PAYOUT_UPDATE): list them, and mark one as sent
 * to the bank (COMPLETED, with the bank's reference) or refused (REJECTED). A payout is processed once: a conditional update moves
 * it out of PENDING only. With Wallet payouts a rejected payout gives its amount back to the driver's Wallet earnings; the give-back
 * is keyed by the payout id, so if it fails, rejecting the payout again only retries it.
 */
@Service
@Slf4j
public class DriverPayoutAdminService {

    private static final Set<String> FINAL_STATUSES = Set.of(PayoutConstants.STATUS_COMPLETED, PayoutConstants.STATUS_REJECTED);

    private final DriverPayoutRepository payouts;
    private final EarningsCalculator calculator;
    private final WalletEarningsClient wallet;
    private final DriverEarningsProperties properties;
    private final Clock clock;

    @Autowired
    public DriverPayoutAdminService(DriverPayoutRepository payouts, EarningsCalculator calculator, WalletEarningsClient wallet,
                                    DriverEarningsProperties properties, Clock clock) {
        this.payouts = payouts;
        this.calculator = calculator;
        this.wallet = wallet;
        this.properties = properties;
        this.clock = clock;
    }

    /** Newest first, at most {@link PayoutConstants#ADMIN_PAGE_MAX} a page; {@code status} null or blank means every status. */
    public Page<DriverPayoutResponse> list(String status, int page, int size) {
        int safeSize = Math.min(PayoutConstants.ADMIN_PAGE_MAX, Math.max(1, size));
        String filter = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        return payouts.findForStaff(filter, Math.max(0, page), safeSize).map(DriverPayoutResponse::from);
    }

    /**
     * @param status COMPLETED (requires the bank's reference) or REJECTED
     * @throws NotFoundException for an unknown payout or one of another organization
     * @throws ConflictException when it was already processed
     */
    public DriverPayoutResponse process(String payoutId, String status, String utrNumber, String note) {
        String target = status == null ? "" : status.trim().toUpperCase();
        if (!FINAL_STATUSES.contains(target)) {
            throw new DriverEarningsServiceException("status must be COMPLETED or REJECTED");
        }
        String utr = utrNumber == null || utrNumber.isBlank() ? null : utrNumber.trim();
        if (PayoutConstants.STATUS_COMPLETED.equals(target) && utr == null) {
            throw new DriverEarningsServiceException("A payout sent to the bank needs the bank's reference (utrNumber)");
        }
        DriverPayoutEntity payout = payouts.findById(payoutId)
                .orElseThrow(() -> new NotFoundException("Payout not found"));
        boolean retryReturn = PayoutConstants.STATUS_REJECTED.equals(target) && PayoutConstants.STATUS_REJECTED.equals(payout.getStatus());
        if (!retryReturn) {
            if (payouts.process(payoutId, PayoutConstants.STATUS_PENDING, target, utr, note, LocalDateTime.now(clock)) == 0) {
                throw new ConflictException("This payout was already processed (" + payout.getStatus() + ")");
            }
        }
        if (PayoutConstants.STATUS_REJECTED.equals(target) && calculator.walletPayouts()) {
            // after the status: a race lost above returns nothing; a failure here is retried by rejecting again
            wallet.returnPayout(payout.getDriverId(), properties.getWalletAppCode(), payout.getId(), Money.of(payout.getRequestedAmount(),
                    payout.getRequestedAmountCurrency() != null ? payout.getRequestedAmountCurrency() : properties.getCurrency()));
        }
        log.info("Payout {} of driver {} marked {}", payoutId, payout.getDriverId(), target);
        return payouts.findById(payoutId).map(DriverPayoutResponse::from)
                .orElseThrow(() -> new NotFoundException("Payout not found"));
    }
}
