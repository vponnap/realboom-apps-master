package com.rider.rideservice.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Hands Redis pub/sub messages to one listener on a single dedicated thread with a bounded queue. One thread keeps
 * the messages in the order Redis delivered them (so a ride's events reach STOMP clients in order), and the bounded
 * queue caps memory: when it is full the message is dropped and counted rather than spawning another thread (the
 * container's default executor started a new thread per message, which neither bounded the work nor kept order).
 * Live updates are hints; a client that misses one re-reads the ride over REST.
 */
@Slf4j
public class OrderedMessageListener implements MessageListener, AutoCloseable {

    /** Drops are logged on the first one and then once per this many, so an overload does not flood the log. */
    private static final long DROP_LOG_EVERY = 1000;

    private final String name;
    private final MessageListener delegate;
    private final ThreadPoolExecutor executor;
    private final AtomicLong dropped = new AtomicLong();

    public OrderedMessageListener(String name, MessageListener delegate, int queueCapacity) {
        this.name = name;
        this.delegate = delegate;
        AtomicInteger threads = new AtomicInteger();
        this.executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                runnable -> {
                    Thread thread = new Thread(runnable, name + "-" + threads.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    /** Called on the Redis subscription thread: only queues the message, never blocks. */
    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            executor.execute(() -> deliver(message, pattern));
        } catch (RejectedExecutionException e) {
            long count = dropped.incrementAndGet();
            if (count == 1 || count % DROP_LOG_EVERY == 0) {
                log.warn("Relay listener '{}' is behind; dropped {} message(s) so far", name, count);
            }
        }
    }

    private void deliver(Message message, byte[] pattern) {
        try {
            delegate.onMessage(message, pattern);
        } catch (RuntimeException e) {
            log.warn("Relay listener '{}' failed on a message: {}", name, e.getMessage());
        }
    }

    /** Messages dropped because the queue was full. */
    public long droppedCount() {
        return dropped.get();
    }

    /** Stops taking messages; queued ones are still delivered (bounded wait). */
    @Override
    public void close() throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(WebSocketConstants.LISTENER_SHUTDOWN_WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
            executor.shutdownNow();
        }
    }
}
