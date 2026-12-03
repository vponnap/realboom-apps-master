package com.rider.customerservice.customer.service;



import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.shared.money.MoneyDefaults;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.customerservice.client.WalletRejectedException;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.dto.WalletGrantRequest;
import com.rider.customerservice.config.WelcomeCreditsProperties;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Grants new customers their welcome credits. Every way a customer row comes to exist (the app, onboarding, a profile
 * created on first read) is covered without touching those paths: a row with no grant date is the work queue. So a
 * wallet outage only delays the credits, and registration never waits for or fails with the wallet. The grant's key is
 * per customer, so a repeat (a crash before the date is stored, a second instance) gives nothing twice.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WelcomeCreditsService {

    private final CustomerRepository customers;
    private final WalletServiceClient wallet;
    private final WelcomeCreditsProperties properties;
    private final Clock clock;

    /** One run; each customer stands alone, except that a wallet outage ends the run. */
    public void grantPending() {
        List<CustomerEntity> pending = customers.findAwaitingWelcomeCredits(properties.getBatchSize());
        for (CustomerEntity customer : pending) {
            try {
                grant(customer);
            } catch (DownstreamUnavailableException e) {
                log.warn("Wallet unavailable; {} customer(s) stay waiting for welcome credits: {}", pending.size(), e.getMessage());
                return;
            } catch (RuntimeException e) {
                log.error("Welcome credits for customer {} failed; they will be retried: {}", customer.getId(), e.getMessage());
            }
        }
    }

    private void grant(CustomerEntity customer) {
        String customerId = customer.getId();
        try {
            wallet.grant(customer.getTenantId(), new WalletGrantRequest(customerId, properties.getAppCode(),
                    Money.of(properties.getAmount(), MoneyDefaults.currency()), WelcomeCreditsConstants.REASON,
                    WelcomeCreditsConstants.REFERENCE_TYPE, customerId),
                    WelcomeCreditsConstants.IDEMPOTENCY_KEY_PREFIX + customerId);
        } catch (WalletRejectedException e) {
            if (!WelcomeCreditsConstants.ALREADY_GRANTED_ERROR.equals(e.errorCode())) {
                throw e;
            }
        }
        customers.markWelcomeCreditsGranted(customerId, LocalDateTime.now(clock));
    }
}
