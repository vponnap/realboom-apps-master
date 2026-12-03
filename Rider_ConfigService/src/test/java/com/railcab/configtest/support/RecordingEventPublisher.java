package com.railcab.configtest.support;

import java.util.ArrayList;
import java.util.List;

import com.railcab.config.outbox.ConfigEventPublisher;

/** Collects published events; can be told to fail like an unreachable Redis. */
public class RecordingEventPublisher implements ConfigEventPublisher {

    private final List<String> messages = new ArrayList<>();
    private volatile boolean failing;
    private volatile String lastChannel;

    @Override
    public synchronized void publish(String channel, String json) {
        if (failing) {
            throw new IllegalStateException("redis down");
        }
        lastChannel = channel;
        messages.add(json);
    }

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    public synchronized List<String> messages() {
        return List.copyOf(messages);
    }

    public String lastChannel() {
        return lastChannel;
    }

    public synchronized void reset() {
        messages.clear();
        failing = false;
        lastChannel = null;
    }
}
