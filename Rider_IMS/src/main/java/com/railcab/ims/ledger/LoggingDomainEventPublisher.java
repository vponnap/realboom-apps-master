package com.railcab.ims.ledger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Default {@link DomainEventPublisher} — logs only. See the port's class comment for why. */
@Component
public class LoggingDomainEventPublisher implements DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingDomainEventPublisher.class);

    @Override
    public void publish(String eventType, String key, Object payload) {
        log.info("domain-event type={} key={} payload={}", eventType, key, payload);
    }
}
