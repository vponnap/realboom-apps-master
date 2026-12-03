package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.BlankText;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.attribution.CustomerAttribution;
import com.railcab.franchise.domain.attribution.CustomerAttributionStore;

/**
 * Keeps the customer attributions of each organization. A franchise named must be one of the organization's; people are taken as
 * the app names them (the app checked them when the customer was brought in). Nothing is ever moved: a later call only fills what
 * is still empty, so the backfill and a retried sign-up are harmless.
 */
@Service
public class CustomerAttributionService implements CustomerAttributionUseCase {

    private static final Logger log = LoggerFactory.getLogger(CustomerAttributionService.class);

    private final CustomerAttributionStore store;
    private final FranchiseStore franchises;
    private final Clock clock;

    public CustomerAttributionService(CustomerAttributionStore store, FranchiseStore franchises, Clock clock) {
        this.store = store;
        this.franchises = franchises;
        this.clock = clock;
    }

    @Override
    public Recorded record(String tenantId, Command command) {
        String tenant = required(tenantId, "The organization");
        String application = required(command.applicationCode(), "applicationCode").toUpperCase(Locale.ROOT);
        String customer = required(command.customerUserId(), "customerUserId");
        if (command.source() == null) {
            throw FranchiseException.invalid("source is required");
        }
        Instant now = clock.instant();
        CustomerAttribution incoming = new CustomerAttribution(tenant, application, customer, command.franchiseId(), command.agentUserId(),
                command.referrerUserId(), command.source(), command.attributedAt() == null ? now : command.attributedAt(), now);
        if (incoming.empty()) {
            throw FranchiseException.invalid("An attribution names a franchise, an agent or a referrer");
        }
        if (incoming.franchiseId() != null && franchises.find(tenant, incoming.franchiseId()).isEmpty()) {
            throw FranchiseException.invalid("Franchise not found in this organization: " + incoming.franchiseId());
        }
        Optional<CustomerAttribution> before = store.find(tenant, application, customer);
        if (before.isPresent() && before.get().filledFrom(incoming, now).samePeople(before.get())) {
            return new Recorded(before.get(), false);
        }
        CustomerAttribution stored = store.upsert(incoming);
        boolean changed = before.map(b -> !b.samePeople(stored)).orElse(true);
        if (changed) {
            log.info("attribution.recorded tenantId={} application={} customer={} source={}", tenant, application, customer, command.source());
        }
        return new Recorded(stored, changed);
    }

    @Override
    public Optional<CustomerAttribution> find(String tenantId, String applicationCode, String customerUserId) {
        String tenant = required(tenantId, "The organization");
        String application = required(applicationCode, "application").toUpperCase(Locale.ROOT);
        return store.find(tenant, application, required(customerUserId, "customer"));
    }

    private static String required(String value, String label) {
        String text = BlankText.toNull(value);
        if (text == null) {
            throw FranchiseException.invalid(label + " is required");
        }
        return text;
    }
}
