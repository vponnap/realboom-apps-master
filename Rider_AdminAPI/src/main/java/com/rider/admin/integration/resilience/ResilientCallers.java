package com.rider.admin.integration.resilience;

import com.railcab.resilient.ResilientCaller;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** One {@link ResilientCaller} per downstream (own breaker, bulkhead and retry), created on first use. */
@Component
public class ResilientCallers {

    private final AdminResilienceProperties properties;
    private final ConcurrentMap<String, ResilientCaller> callers = new ConcurrentHashMap<>();

    public ResilientCallers(AdminResilienceProperties properties) {
        this.properties = properties;
    }

    public ResilientCaller get(String downstream) {
        return callers.computeIfAbsent(downstream,
                name -> new ResilientCaller(name, properties.profileFor(name)));
    }
}
