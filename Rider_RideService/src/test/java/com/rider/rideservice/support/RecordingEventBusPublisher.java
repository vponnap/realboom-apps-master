package com.rider.rideservice.support;

import com.rider.rideservice.events.EventBusPublisher;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Fake {@link EventBusPublisher} that records every publish and can be told to fail, simulating a crash. */
public class RecordingEventBusPublisher implements EventBusPublisher {

    /** One recorded publish. */
    public record Published(String topic, Object payload) {
    }

    private final List<Published> events = new CopyOnWriteArrayList<>();
    private volatile boolean failing;

    @Override
    public void publish(String topic, Object payload) {
        if (failing) {
            throw new IllegalStateException("simulated crash while publishing");
        }
        events.add(new Published(topic, payload));
    }

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    public List<Published> onTopic(String topic) {
        return events.stream().filter(e -> e.topic().equals(topic)).toList();
    }

    public void clear() {
        events.clear();
        failing = false;
    }
}
