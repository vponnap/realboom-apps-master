package com.railcab.reports.configuration.web;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import io.netty.channel.ChannelOption;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollChannelOption;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

@Configuration
public class WebClientConfig {

    @Value("${webclient.switch.max-connections:500}")
    private int maxConnections;

    @Value("${webclient.switch.pending-acquire-max-count:1000}")
    private int pendingAcquireMaxCount;

    @Value("${webclient.switch.pending-acquire-timeout:45}")
    private int pendingAcquireTimeoutSeconds;

    @Value("${webclient.switch.max-idle-time:180}")
    private int maxIdleTimeSeconds;

    @Value("${webclient.switch.max-life-time:10}")
    private int maxLifeTimeMinutes;

    @Value("${webclient.switch.evict-in-background:120}")
    private int evictInBackgroundSeconds;

    @Value("${webclient.switch.connect-timeout:5000}")
    private int connectTimeoutMillis;

    @Value("${webclient.switch.response-timeout:180}")
    private int responseTimeoutSeconds;

    @Value("${webclient.switch.max-in-memory-size:10485760}")
    private int maxInMemorySize;

    @Value("${webclient.switch.tcp-keepalive-idle:300}")
    private int tcpKeepAliveIdle;

    @Value("${webclient.switch.tcp-keepalive-interval:60}")
    private int tcpKeepAliveInterval;

    @Value("${webclient.switch.tcp-keepalive-count:8}")
    private int tcpKeepAliveCount;

    @Bean(name = "reportsWebClient")
    public WebClient webClientConfig() {

        ConnectionProvider connectionProvider = ConnectionProvider.builder("reports-connection-pool")
            .maxConnections(maxConnections)
            .pendingAcquireMaxCount(pendingAcquireMaxCount)
            .pendingAcquireTimeout(Duration.ofSeconds(pendingAcquireTimeoutSeconds))
            .maxIdleTime(Duration.ofSeconds(maxIdleTimeSeconds))
            .maxLifeTime(Duration.ofMinutes(maxLifeTimeMinutes))
            .evictInBackground(Duration.ofSeconds(evictInBackgroundSeconds))
            .build();

        HttpClient httpClient = HttpClient.create(connectionProvider)


            .secure(sslContextSpec -> {
                try {
                    sslContextSpec.sslContext(
                        SslContextBuilder.forClient()
                            .trustManager(InsecureTrustManagerFactory.INSTANCE)
                            .build()
                    );
                } catch (Exception e) {
                    throw new RuntimeException("SSL configuration failed", e);
                }
            })

            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMillis)
            .responseTimeout(Duration.ofSeconds(responseTimeoutSeconds))
            .option(ChannelOption.SO_KEEPALIVE, true);
        if (Epoll.isAvailable()) {
            httpClient = httpClient
                .option(EpollChannelOption.TCP_KEEPIDLE, tcpKeepAliveIdle)
                .option(EpollChannelOption.TCP_KEEPINTVL, tcpKeepAliveInterval)
                .option(EpollChannelOption.TCP_KEEPCNT, tcpKeepAliveCount);
        }

        ExchangeStrategies strategies = ExchangeStrategies.builder()
            .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(maxInMemorySize))
            .build();

        return WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(httpClient))
            .exchangeStrategies(strategies)
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
            .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
            .build();
    }
}
