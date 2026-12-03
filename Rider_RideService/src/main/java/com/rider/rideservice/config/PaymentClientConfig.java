package com.rider.rideservice.config;

import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.CustomerClientConstants;
import com.rider.rideservice.client.PaymentClientConstants;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

/**
 * WebClient and resilient caller of Rider_PaymentService's internal API (direct collections). Same timeouts and correlation as the
 * other clients ({@link WebClientConfig}); the shared service token authenticates, and the organization is set per call from the
 * ride (the calls come from a background job, which has no session to propagate).
 */
@Configuration
public class PaymentClientConfig {

    @Bean
    public WebClient paymentServiceWebClient(HttpClient ridServiceHttpClient,
                                             @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                             @Value("${services.payment.base-url}") String baseUrl,
                                             @Value("${rider.internal.service-token}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(ridServiceHttpClient))
                .filter(correlationIdPropagatingFilter)
                .defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(baseUrl)
                .build();
    }

    @Bean
    public ResilientCaller paymentResilientCaller(DownstreamResilienceProperties properties) {
        return new ResilientCaller(PaymentClientConstants.PAYMENT_DOWNSTREAM, properties.getPayment().toProfile());
    }
}
