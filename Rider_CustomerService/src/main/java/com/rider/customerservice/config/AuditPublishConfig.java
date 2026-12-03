package com.rider.customerservice.config;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.shared.constants.HttpHeaderConstants;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** UTC clock plus the resilient client used to report domain audit events to Rider_AuditService. */
@Configuration
@RequiredArgsConstructor
public class AuditPublishConfig {

    /** Header Rider_AuditService expects on service-to-service ingest. */
    static final String SERVICE_TOKEN_HEADER = HttpHeaderConstants.SERVICE_TOKEN_HEADER;

    private final DownstreamResilienceProperties resilience;
    private final HttpClientProperties http;

    @Bean
    public Clock utcClock() {
        return Clock.systemUTC();
    }

    @Bean
    public ResilientCaller auditResilientCaller() {
        return new ResilientCaller("audit-service", resilience.getAudit().toProfile());
    }

    @Bean
    public WebClient auditServiceWebClient(AuditPublishProperties props,
                                           @Value("${rider.internal.service-token:}") String serviceToken) {
        HttpClient client = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, http.getConnectTimeoutMs())
                .responseTimeout(Duration.ofMillis(http.getResponseTimeoutMs()))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(http.getReadTimeoutMs(), TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(http.getWriteTimeoutMs(), TimeUnit.MILLISECONDS)));
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(client))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(props.getUrl())
                .defaultHeader(SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }
}
