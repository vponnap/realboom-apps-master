package com.matrimonial.api.service.payment.gateway;

import com.matrimonial.api.util.ServiceCallConstants;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.PaymentsProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.workflow.ServiceTokens;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * Hands out the client for a gateway name. Every real gateway (Razorpay, PayU, Toucan) is reached through
 * Rider_PaymentService, which picks the processor; only the development gateway is local. Offline money never goes through
 * a client. The active gateway is read live from the operational settings, so an ops-side switch applies to the next payment.
 */
@Component
public class PaymentGatewayClientResolver {

    private final OperationalSettingsService settings;
    private final WebClient webClient;
    private final ResilientCaller caller;
    private final Map<DomainEnums.PaymentGatewayType, PaymentGatewayClient> clients = new EnumMap<>(DomainEnums.PaymentGatewayType.class);

    public PaymentGatewayClientResolver(OperationalSettingsService settings, PaymentsProperties properties, InternalServiceProperties internal) {
        this.settings = settings;
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        this.webClient = WebClient.builder().baseUrl(properties.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .filter(ServiceTokens.filter(internal.getWorkflowJwtSecret(), PlatformPaymentGatewayClient.SOURCE_SERVICE))
                .build();
        this.caller = new ResilientCaller(PaymentGatewayConstants.PAYMENTS_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
    }

    public PaymentGatewayClient resolveActive() {
        return resolve(settings.activePaymentGatewayProvider());
    }

    public synchronized PaymentGatewayClient resolve(DomainEnums.PaymentGatewayType type) {
        if (type == DomainEnums.PaymentGatewayType.OFFLINE) {
            throw new IllegalStateException("Offline payments are settled by hand and have no gateway client");
        }
        return clients.computeIfAbsent(type, t -> t == DomainEnums.PaymentGatewayType.DEV_LOGGING
                ? new DevPaymentGatewayClient() : new PlatformPaymentGatewayClient(t, webClient, caller));
    }
}
