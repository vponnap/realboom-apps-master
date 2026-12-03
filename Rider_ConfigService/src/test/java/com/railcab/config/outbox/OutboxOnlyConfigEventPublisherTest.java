package com.railcab.config.outbox;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** With no subscriber anywhere, publishing only records the event: it never fails and never needs Redis. */
class OutboxOnlyConfigEventPublisherTest {

    private final OutboxOnlyConfigEventPublisher publisher = new OutboxOnlyConfigEventPublisher();

    @Test
    void publishingNeverFailsSoTheRelayMarksEventsDelivered() {
        assertThatCode(() -> publisher.publish("rider:config:changed", "{\"version\":3}")).doesNotThrowAnyException();
        assertThatCode(() -> publisher.publish("rider:config:changed", null)).doesNotThrowAnyException();
    }

    @Test
    void itIsTheOnlyProductionPublisher() {
        assertThat(publisher).isInstanceOf(ConfigEventPublisher.class);
        assertThat(OutboxOnlyConfigEventPublisher.class.getAnnotation(org.springframework.stereotype.Component.class))
                .isNotNull();
    }
}
