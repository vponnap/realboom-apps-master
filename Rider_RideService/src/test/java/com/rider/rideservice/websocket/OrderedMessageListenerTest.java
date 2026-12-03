package com.rider.rideservice.websocket;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** One thread per listener keeps Redis order, the queue is bounded, and a failing message does not stop the rest. */
class OrderedMessageListenerTest {

    private static Message message(String body) {
        Message m = mock(Message.class);
        when(m.getBody()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
        return m;
    }

    @Test
    void deliversEveryMessageInArrivalOrderOnOneThread() throws Exception {
        List<String> seen = new CopyOnWriteArrayList<>();
        List<String> threads = new CopyOnWriteArrayList<>();
        CountDownLatch done = new CountDownLatch(500);
        MessageListener delegate = (m, p) -> {
            seen.add(new String(m.getBody(), StandardCharsets.UTF_8));
            threads.add(Thread.currentThread().getName());
            done.countDown();
        };
        List<Message> messages = new java.util.ArrayList<>();
        for (int i = 0; i < 500; i++) {
            messages.add(message("m" + i));
        }

        try (OrderedMessageListener listener = new OrderedMessageListener("t", delegate, 1000)) {
            messages.forEach(m -> listener.onMessage(m, null));
            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(listener.droppedCount()).isZero();
        }

        assertThat(seen).containsExactlyElementsOf(messages.stream()
                .map(m -> new String(m.getBody(), StandardCharsets.UTF_8)).toList());
        assertThat(threads).allMatch("t-1"::equals);
    }

    @Test
    void dropsAndCountsWhenTheQueueIsFull() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        MessageListener blocking = (m, p) -> {
            started.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };

        try (OrderedMessageListener listener = new OrderedMessageListener("full", blocking, 2)) {
            listener.onMessage(message("busy"), null);
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            listener.onMessage(message("q1"), null);
            listener.onMessage(message("q2"), null);
            listener.onMessage(message("dropped1"), null);
            listener.onMessage(message("dropped2"), null);

            assertThat(listener.droppedCount()).isEqualTo(2);
            release.countDown();
        }
    }

    @Test
    void aFailingMessageDoesNotStopTheNextOnes() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        MessageListener delegate = (m, p) -> {
            if ("bad".equals(new String(m.getBody(), StandardCharsets.UTF_8))) {
                throw new IllegalStateException("boom");
            }
            done.countDown();
        };

        try (OrderedMessageListener listener = new OrderedMessageListener("f", delegate, 10)) {
            listener.onMessage(message("bad"), null);
            listener.onMessage(message("good"), null);
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void closeDeliversWhatIsQueuedThenRejects() throws Exception {
        List<String> seen = new CopyOnWriteArrayList<>();
        OrderedMessageListener listener = new OrderedMessageListener("c", (m, p) ->
                seen.add(new String(m.getBody(), StandardCharsets.UTF_8)), 10);
        listener.onMessage(message("a"), null);
        listener.onMessage(message("b"), null);

        listener.close();
        listener.onMessage(message("late"), null);

        assertThat(seen).containsExactly("a", "b");
        assertThat(listener.droppedCount()).isEqualTo(1);
    }
}
