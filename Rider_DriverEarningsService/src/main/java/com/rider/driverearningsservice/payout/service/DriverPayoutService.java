package com.rider.driverearningsservice.payout.service;

import com.rider.driverearningsservice.earnings.service.EarningsCalculator;
import com.rider.driverearningsservice.payout.PayoutConstants;
import com.rider.driverearningsservice.payout.dto.DriverPayoutRequest;
import com.rider.driverearningsservice.payout.dto.DriverPayoutResponse;
import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.security.TenantAccess;
import com.rider.driverearningsservice.client.WalletEarningsClient;
import com.rider.driverearningsservice.earnings.service.DriverEarningsProperties;
import org.springframework.beans.factory.annotation.Autowired;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Ported business rules from Rider_BookingsAPI's DriverEarningsService#requestPayout: one
 * pending payout at a time, requested amount capped at what's actually available (re-derived
 * live via EarningsCalculator, not cached), bank details required. Unlike the monolith, bank
 * details come from the request itself rather than a stored driver profile — see
 * DriverPayoutEntity's javadoc.
 */
@Service
@Slf4j
public class DriverPayoutService {

    private final DriverPayoutRepository payoutRepository;
    private final EarningsCalculator earningsCalculator;
    private final WalletEarningsClient wallet;
    private final DriverEarningsProperties properties;

    /** Without Wallet payouts. */
    public DriverPayoutService(DriverPayoutRepository payoutRepository, EarningsCalculator earningsCalculator) {
        this(payoutRepository, earningsCalculator, null, new DriverEarningsProperties());
    }

    @Autowired
    public DriverPayoutService(DriverPayoutRepository payoutRepository, EarningsCalculator earningsCalculator,
                               WalletEarningsClient wallet, DriverEarningsProperties properties) {
        this.payoutRepository = payoutRepository;
        this.earningsCalculator = earningsCalculator;
        this.wallet = wallet;
        this.properties = properties;
    }

    /**
     * With Wallet payouts the amount is taken from the driver's Wallet earnings first (keyed by the payout id, so it can never be
     * more than they earned, and a repeat takes nothing twice), then the request is stored; if storing fails the amount is given
     * back. No database transaction is held open across the Wallet call.
     */
    public DriverPayoutResponse requestPayout(String driverId, DriverPayoutRequest request, String authorizationHeader) {
        if (payoutRepository.existsByDriverIdAndStatus(driverId, PayoutConstants.STATUS_PENDING)) {
            throw new DriverEarningsServiceException(
                    "A payout request is already pending for this driver. Wait for it to be processed before requesting another.");
        }

        String currency = properties.getCurrency();
        if (!currency.equalsIgnoreCase(request.requestedAmount().code())) {
            throw new DriverEarningsServiceException("Payouts are made in " + currency + "; the requested amount is in "
                    + request.requestedAmount().code() + ".");
        }
        BigDecimal requested = request.requestedAmount().value();
        BigDecimal available = earningsCalculator.availableForPayout(driverId, authorizationHeader);
        if (requested.compareTo(available) > 0) {
            throw new DriverEarningsServiceException(
                    "Requested amount exceeds what's available for payout (available: " + available.toPlainString() + ").");
        }

        LocalDateTime now = LocalDateTime.now();
        DriverPayoutEntity payout = DriverPayoutEntity.builder()
                .id(UUID.randomUUID().toString())
                .driverId(driverId)
                .tenantId(TenantAccess.stamp())
                .requestedAmount(requested.setScale(2, RoundingMode.HALF_UP))
                .requestedAmountCurrency(currency)
                .status(PayoutConstants.STATUS_PENDING)
                .accountHolderName(request.accountHolderName())
                .accountNumber(request.accountNumber())
                .ifscCode(request.ifscCode())
                .bankName(request.bankName())
                .requestedAt(now)
                .build();

        boolean fromWallet = earningsCalculator.walletPayouts() && wallet != null;
        if (fromWallet) {
            wallet.bookPayout(driverId, properties.getWalletAppCode(), payout.getId(), Money.of(payout.getRequestedAmount(), currency));
        }
        DriverPayoutEntity saved;
        try {
            saved = payoutRepository.save(payout);
        } catch (RuntimeException e) {
            if (fromWallet) {
                log.error("Payout {} of driver {} could not be stored; giving the amount back to their Wallet earnings", payout.getId(), driverId);
                wallet.returnPayout(driverId, properties.getWalletAppCode(), payout.getId(), Money.of(payout.getRequestedAmount(), currency));
            }
            throw e;
        }
        log.info("Payout requested id={} driverId={} amount={} fromWallet={}", saved.getId(), driverId, saved.getRequestedAmount(), fromWallet);
        return DriverPayoutResponse.from(saved);
    }

    public List<DriverPayoutResponse> getPayoutHistory(String driverId) {
        return payoutRepository.findTop50ByDriverIdOrderByRequestedAtDesc(driverId).stream()
                .map(DriverPayoutResponse::from)
                .toList();
    }
}
