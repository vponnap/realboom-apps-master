package com.rider.rideservice.config;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.CustomerClientConstants;
import com.rider.rideservice.client.WalletClientConstants;
import com.rider.rideservice.shared.tracing.CorrelationIdFilter;
import com.rider.rideservice.shared.tracing.TracingConstants;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * WebClient (WebFlux) beans for the outbound inter-service HTTP clients.
 * Controllers in this service remain plain blocking @RestController endpoints —
 * PricingServiceClient/DispatchServiceClient call these synchronously via
 * .retrieve().bodyToMono(X.class).block(), so no reactive programming model
 * leaks into the rest of the service.
 *
 * Base URLs are resolved once in application.properties (services.pricing.base-url /
 * services.dispatch.base-url / services.location.base-url), each itself defaulting from
 * PRICING_SERVICE_URL / DISPATCH_SERVICE_URL / LOCATION_SERVICE_URL env vars — kept out
 * of the @Value annotations here to avoid doubly-nested ${..:..} default syntax.
 *
 * Connect/read/write/response timeouts are configurable (rider.http-client.*) and
 * applied identically to both outbound clients via a shared reactor-netty HttpClient
 * wired into each WebClient through ReactorClientHttpConnector — a downstream service
 * hanging must not be able to hang a ride-creation/dispatch/payment-callback request
 * indefinitely.
 *
 * Every WebClient below also carries {@link #correlationIdPropagatingFilter}, so the
 * {@link CorrelationIdFilter}-assigned id for the inbound request that triggered this outbound
 * call is forwarded to Pricing/Location/Dispatch/NMS — those services can adopt the same
 * CorrelationIdFilter (reading rather than minting the header) to keep one id traceable across
 * the whole call chain.
 */
@Configuration
public class WebClientConfig {

    /**
     * Injected by name everywhere below: Spring Cloud also registers a @Primary load-balancer
     * ExchangeFilterFunction, so an unqualified injection by type silently picked THAT one, sent every call
     * through a service-id lookup ("No servers available for service: bestride-pricing-container") and left
     * this filter off the client.
     */
    @Bean
    public ExchangeFilterFunction correlationIdPropagatingFilter() {
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
            String correlationId = MDC.get(TracingConstants.CORRELATION_MDC_KEY);
            if (correlationId == null) {
                return Mono.just(request);
            }
            return Mono.just(ClientRequest.from(request)
                    .header(TracingConstants.CORRELATION_HEADER, correlationId)
                    .build());
        });
    }

    @Bean
    public HttpClient ridServiceHttpClient(
            @Value("${rider.http-client.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${rider.http-client.read-timeout-ms:5000}") int readTimeoutMs,
            @Value("${rider.http-client.write-timeout-ms:5000}") int writeTimeoutMs,
            @Value("${rider.http-client.response-timeout-ms:5000}") int responseTimeoutMs) {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)
                .responseTimeout(Duration.ofMillis(responseTimeoutMs))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(readTimeoutMs, TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(writeTimeoutMs, TimeUnit.MILLISECONDS)));
    }

    @Bean
    public WebClient pricingServiceWebClient(HttpClient ridServiceHttpClient,
                                              @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                              @Value("${services.pricing.base-url}") String baseUrl,
                                              @Value("${rider.internal.service-token}") String serviceToken) {
        // Ride creation prices the ride with no end-user token in hand, so it calls Pricing's internal
        // endpoints with the shared service token (same scheme as the customer client below).
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .filter(TenantIdPropagation.filter())
                .defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(baseUrl)
                .build();
    }

    @Bean
    public WebClient dispatchServiceWebClient(HttpClient ridServiceHttpClient,
                                               @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                               @Value("${services.dispatch.base-url}") String baseUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .filter(TenantIdPropagation.filter())
                .baseUrl(baseUrl)
                .build();
    }

    @Bean
    public WebClient locationServiceWebClient(HttpClient ridServiceHttpClient,
                                               @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                               @Value("${services.location.base-url}") String baseUrl,
                                               @Value("${rider.internal.service-token}") String serviceToken) {
        // Route lookup at ride creation has no end-user token, so it uses Location's service-token endpoint.
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .filter(TenantIdPropagation.filter())
                .defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(baseUrl)
                .build();
    }

    @Bean
    public WebClient nmsServiceWebClient(HttpClient ridServiceHttpClient,
                                          @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                          @Value("${services.nms.base-url}") String baseUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .filter(TenantIdPropagation.filter())
                .baseUrl(baseUrl)
                .build();
    }

    @Bean
    public WebClient customerServiceWebClient(HttpClient ridServiceHttpClient,
                                               @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                               @Value("${services.customer.base-url}") String baseUrl,
                                               @Value("${rider.internal.service-token}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .filter(TenantIdPropagation.filter())
                .defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(baseUrl)
                .build();
    }

    @Bean
    public WebClient walletServiceWebClient(HttpClient ridServiceHttpClient,
                                            @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                            @Value("${services.wallet.base-url}") String baseUrl,
                                            @Value("${rider.internal.service-token}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .filter(TenantIdPropagation.filter())
                .defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .defaultHeader(WalletClientConstants.SERVICE_NAME_HEADER, WalletClientConstants.SERVICE_NAME)
                .baseUrl(baseUrl)
                .build();
    }
}
