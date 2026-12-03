package com.rider.rideservice.websocket;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Cross-instance STOMP relay over Redis pub/sub ({@code rider.websocket-relay.*}). */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "rider.websocket-relay")
public class WebSocketRelayProperties {

    /** Off only for a context with no Redis to subscribe to (see RedisConfig). */
    private boolean enabled = true;

    /** Messages each relay listener may hold waiting for its thread; beyond that new ones are dropped and counted. */
    @Min(1)
    private int queueCapacity = 10_000;
}
