package com.rider.rideservice.config;

import com.rider.rideservice.websocket.OrderedMessageListener;
import com.rider.rideservice.websocket.WebSocketRelayListener;
import com.rider.rideservice.websocket.WebSocketConstants;
import com.rider.rideservice.websocket.WebSocketRelayProperties;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import com.rider.rideservice.signaling.SignalingConstants;
import com.rider.rideservice.signaling.SignalingRelayListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettucePoolingClientConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.time.Duration;

/**
 * Redis wiring for two independent uses: {@link com.rider.rideservice.service.RideLockService}'s
 * short-lived state-transition locks (plain String template, key set to a fencing-token value
 * with a TTL), and {@link WebSocketRelayPublisher}/{@link WebSocketRelayListener}'s pub/sub
 * relay that makes the STOMP broadcast work across more than one service instance.
 */
@Configuration
public class RedisConfig {

    /**
     * Pooled rather than the single-shared-connection default. Lettuce's regular commands are
     * already multiplexed over one connection (a pool isn't needed for throughput the way a
     * JDBC driver needs one), but with virtual threads enabled ({@code
     * spring.threads.virtual.enabled=true}) this service can have far more concurrent lock/relay
     * operations in flight than before — a pool of a few connections means one dropped
     * connection doesn't stall every in-flight Redis command at once, and bounds how many
     * concurrent commands this instance can push at the broker.
     */
    @Bean
    public RedisConnectionFactory redisConnectionFactory(
            RedisProperties props,
            @Value("${spring.data.redis.pool.max-active:16}") int maxActive,
            @Value("${spring.data.redis.pool.max-idle:16}") int maxIdle,
            @Value("${spring.data.redis.pool.min-idle:4}") int minIdle) {
        GenericObjectPoolConfig<?> poolConfig = new GenericObjectPoolConfig<>();
        poolConfig.setMaxTotal(maxActive);
        poolConfig.setMaxIdle(maxIdle);
        poolConfig.setMinIdle(minIdle);

        var builder = LettucePoolingClientConfiguration.builder()
                .poolConfig(poolConfig)
                .commandTimeout(props.getTimeout() != null ? props.getTimeout() : Duration.ofSeconds(5));
        if (props.getSsl().isEnabled()) builder.useSsl();
        RedisStandaloneConfiguration server = new RedisStandaloneConfiguration(props.getHost(), props.getPort());
        server.setDatabase(props.getDatabase());
        if (props.getUsername() != null && !props.getUsername().isBlank()) server.setUsername(props.getUsername());
        if (props.getPassword() != null) server.setPassword(props.getPassword());
        return new LettuceConnectionFactory(server, builder.build());
    }

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    /** Relay listener behind its own ordered, bounded queue (see {@link OrderedMessageListener}). */
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(prefix = "rider.websocket-relay", name = "enabled", matchIfMissing = true)
    public OrderedMessageListener orderedWebSocketRelayListener(WebSocketRelayListener webSocketRelayListener,
                                                                WebSocketRelayProperties properties) {
        return new OrderedMessageListener(WebSocketConstants.RELAY_LISTENER_NAME, webSocketRelayListener,
                properties.getQueueCapacity());
    }

    /** Call-signaling listener behind its own queue, so a slow socket send there never holds up ride updates. */
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(prefix = "rider.websocket-relay", name = "enabled", matchIfMissing = true)
    public OrderedMessageListener orderedSignalingRelayListener(SignalingRelayListener signalingRelayListener,
                                                                WebSocketRelayProperties properties) {
        return new OrderedMessageListener(WebSocketConstants.SIGNALING_LISTENER_NAME, signalingRelayListener,
                properties.getQueueCapacity());
    }

    /**
     * Unlike {@code StringRedisTemplate} (Lettuce connects lazily, on first command), this
     * container's {@code start()} subscribes eagerly and fails application-context startup if
     * Redis isn't reachable yet — {@code rider.websocket-relay.enabled=false} (see
     * RideServiceApplicationTests) opts a test context out of that requirement without
     * disabling the feature in real deployments (default: enabled).
     * <p>
     * Messages are handed to each {@link OrderedMessageListener} on the subscription thread itself (a synchronous
     * task executor): the listener only queues them, and its single thread does the work in Redis order. The
     * container's default executor started a new, unbounded thread per message, which neither kept order nor
     * bounded the work. The subscription executor keeps the default.
     */
    @Bean
    @ConditionalOnProperty(prefix = "rider.websocket-relay", name = "enabled", matchIfMissing = true)
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory,
            @Qualifier("orderedWebSocketRelayListener") OrderedMessageListener orderedWebSocketRelayListener,
            @Qualifier("orderedSignalingRelayListener") OrderedMessageListener orderedSignalingRelayListener) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.setTaskExecutor(new SyncTaskExecutor());
        container.setSubscriptionExecutor(new SimpleAsyncTaskExecutor(WebSocketConstants.SUBSCRIPTION_THREAD_PREFIX));
        container.addMessageListener(orderedWebSocketRelayListener, new ChannelTopic(WebSocketConstants.RELAY_CHANNEL));
        container.addMessageListener(orderedSignalingRelayListener, new ChannelTopic(SignalingConstants.RELAY_CHANNEL));
        return container;
    }
}
