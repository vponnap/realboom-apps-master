package com.rider.driverearningsservice.config;

import com.rider.driverearningsservice.client.ClientConstants;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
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

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * WebClients for this service's outbound HTTP clients. This service owns no ride/rating/
 * dispatch data itself — earnings/trips/performance are computed live from the services
 * that already own it (RideService for fares, CustomerService for ratings, DispatchService
 * for accept/decline/expiry counts), rather than duplicating a ledger here.
 */
@Configuration
@RequiredArgsConstructor
public class WebClientConfig {

    private final HttpClientProperties httpClientProperties;

    @Bean
    public WebClient rideServiceWebClient(
            @Value("${services.ride.base-url:http://localhost:9115/api/v1/ride}") String rideServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(rideServiceUrl)
                .build();
    }

    @Bean
    public WebClient customerServiceWebClient(
            @Value("${services.customer.base-url:http://localhost:9107/api/v1/customer}") String customerServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(customerServiceUrl)
                .build();
    }

    /**
     * Rider_DispatchService's driver-facing endpoints are currently permitAll() at its own
     * SecurityConfig layer (network-level trust, not yet a per-caller JWT check — see its
     * own SecurityConfig javadoc), so no auth header is set here.
     */
    @Bean
    public WebClient dispatchServiceWebClient(
            @Value("${services.dispatch.base-url:http://localhost:9108/api/v1/dispatch}") String dispatchServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(dispatchServiceUrl)
                .build();
    }

    /**
     * Rider_WalletService's internal API (driver earnings and payouts): the shared service token as a default header, the caller's
     * organization forwarded as X-Tenant-Id. Used only with {@code rider.driver-earnings.wallet-payouts-enabled}.
     */
    @Bean
    public WebClient walletServiceWebClient(
            @Value("${services.wallet.base-url:http://localhost:9121/api/v1/wallet/internal}") String walletServiceUrl,
            @Value("${rider.internal.service-token:}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .defaultHeader(ClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(walletServiceUrl)
                .build();
    }

    private HttpClient buildHttpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, httpClientProperties.getConnectTimeoutMs())
                .responseTimeout(Duration.ofMillis(httpClientProperties.getResponseTimeoutMs()))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(httpClientProperties.getReadTimeoutMs(), TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(httpClientProperties.getWriteTimeoutMs(), TimeUnit.MILLISECONDS)));
    }
}
