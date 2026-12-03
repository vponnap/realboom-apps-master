package com.railcab.train.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.notification.TrainNotifier.Recipient;

import reactor.core.publisher.Mono;

class NmsTrainNotifierTest {

    private static ResilientCaller caller() {
        return new ResilientCaller("nms-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withBreaker(10, 2, 50f, Duration.ofSeconds(30)));
    }

    private static NmsTrainNotifier notifier(String url, ExchangeFunction ex) {
        return new NmsTrainNotifier(WebClient.builder().exchangeFunction(ex), caller(), url, "k");
    }

    private static final Recipient WHO = new Recipient("u1", "a@b.com", null);

    private static Mono<ClientResponse> respond(HttpStatus s) {
        return Mono.just(ClientResponse.create(s).header("Content-Type", "text/plain").body("x").build());
    }

    @Test
    void sendsThroughNms() {
        AtomicInteger calls = new AtomicInteger();
        notifier("http://nms.invalid", req -> {
            calls.incrementAndGet();
            return respond(HttpStatus.OK);
        }).notifyUser(WHO, Event.BOOKING_CONFIRMED, Map.of("pnr", "1"));
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void aFailingNmsIsNeverRetriedAndNeverThrows() {
        AtomicInteger calls = new AtomicInteger();
        NmsTrainNotifier n = notifier("http://nms.invalid", req -> {
            calls.incrementAndGet();
            return respond(HttpStatus.SERVICE_UNAVAILABLE);
        });
        assertThatCode(() -> n.notifyUser(WHO, Event.BOOKING_FAILED, Map.of())).doesNotThrowAnyException();
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void anOpenBreakerStopsCallingNms() {
        AtomicInteger calls = new AtomicInteger();
        NmsTrainNotifier n = notifier("http://nms.invalid", req -> {
            calls.incrementAndGet();
            return respond(HttpStatus.BAD_GATEWAY);
        });
        for (int i = 0; i < 4; i++) {
            n.notifyUser(WHO, Event.REFUND_COMPLETED, Map.of());
        }
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void withoutAnNmsUrlNothingIsSentAnywhere() {
        AtomicInteger calls = new AtomicInteger();
        NmsTrainNotifier n = notifier("", req -> {
            calls.incrementAndGet();
            return respond(HttpStatus.OK);
        });
        assertThatCode(() -> n.notifyUser(WHO, Event.TDR_FILED, Map.of())).doesNotThrowAnyException();
        assertThat(calls.get()).isZero();
    }
}
