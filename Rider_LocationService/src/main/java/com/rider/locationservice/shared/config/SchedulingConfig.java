package com.rider.locationservice.shared.config;

import com.rider.locationservice.shared.LocationCommonConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.redis.spring.RedisLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Scheduling, lease locks and the beans the stale-driver sweeper needs: a Redis-backed ShedLock
 * provider (this service has no SQL database), the system clock, and the Dispatch WebClient.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT1M")
@RequiredArgsConstructor
public class SchedulingConfig {

    private final HttpClientProperties httpClientProperties;

    /** Lease-lock provider storing locks in Redis under the {@code rider-location} namespace. */
    @Bean
    public LockProvider lockProvider(RedisConnectionFactory connectionFactory) {
        return new RedisLockProvider(connectionFactory, LocationCommonConstants.LOCK_NAMESPACE);
    }

    /** System clock; replaced by a controllable clock in tests. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Client for Dispatch internal endpoints, authenticated with the shared service token. */
    @Bean("dispatchWebClient")
    public WebClient dispatchWebClient(
            @Value("${dispatch.service.url:http://localhost:9108}") String dispatchUrl,
            @Value("${rider.internal.service-token:}") String serviceToken) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, httpClientProperties.getConnectTimeoutMs())
                .responseTimeout(Duration.ofMillis(httpClientProperties.getResponseTimeoutMs()))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(httpClientProperties.getReadTimeoutMs(), TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(httpClientProperties.getWriteTimeoutMs(), TimeUnit.MILLISECONDS)));
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(dispatchUrl + LocationCommonConstants.API_V1_PATH)
                .defaultHeader(LocationCommonConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }
}
