package com.rider.workflowservice.config;

import com.rider.workflowservice.security.GatewayElevation;
import com.rider.workflowservice.common.CommonConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.rider.workflowservice.security.JwtProperties;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

/**
 * A single, base-URL-less WebClient for the one outbound call this service ever makes: the
 * best-effort callback POST in {@code com.rider.workflowservice.flowable.
 * WorkflowCallbackListener}. There's no fixed target service to point a base URL at — each
 * process instance supplies its own absolute callbackUrl — so this is deliberately generic,
 * unlike Rider_DispatchService's WebClientConfig (which builds one WebClient per fixed
 * downstream service).
 *
 * The callback target (Rider_OnboardingService's /internal/workflow-callback) is itself
 * guarded by a JwtAuthFilter requiring a bearer token signed with the same shared jwt.secret
 * this service already holds, so a service-identity token is minted for every outbound request
 * (see {@link OutboundHttp}). Every WebClient here has explicit network timeouts and forwards the
 * correlation id.
 */
@Configuration
public class WebClientConfig {

    /**
     * Eureka-aware builder, used only to reach UAM by its service name when no explicit address is configured.
     * Other clients here use a plain builder: their addresses are explicit URLs, which a load-balanced client
     * would try to look up as service names.
     */
    @Bean
    @LoadBalanced
    public WebClient.Builder loadBalancedWebClientBuilder() {
        return WebClient.builder();
    }

    /**
     * Rider_DMS client: found at {@code dms.service.url} or, when empty, by its Eureka name. DMS's gateway filter rejects
     * any call without the shared {@code X-Gateway-Token}, so it is attached to every request, and a larger in-memory
     * buffer lets a file up to DMS's 10 MB limit be read whole.
     */
    @Bean
    @org.springframework.beans.factory.annotation.Qualifier("dmsWebClient")
    public WebClient dmsWebClient(@org.springframework.beans.factory.annotation.Value("${dms.service.url:}") String url,
                                  @org.springframework.beans.factory.annotation.Value("${dms.service.discovery-url:http://REALBOOM-DMS/api/v1/dms}") String discoveryUrl,
                                  @LoadBalanced WebClient.Builder loadBalanced,
                                  @org.springframework.beans.factory.annotation.Value("${dms.gateway-forward-key:}") String forwardKey,
                                  @org.springframework.beans.factory.annotation.Value("${workflow.http.connect-timeout-ms:3000}") long connectMs,
                                  @org.springframework.beans.factory.annotation.Value("${workflow.http.dms-response-timeout-ms:60000}") long responseMs) {
        boolean explicit = url != null && !url.isBlank();
        WebClient.Builder builder = (explicit ? WebClient.builder() : loadBalanced.clone())
                .clientConnector(OutboundHttp.connector(Duration.ofMillis(connectMs), Duration.ofMillis(responseMs)))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(explicit ? url.trim().replaceAll("/+$", "") : discoveryUrl)
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(12 * 1024 * 1024));
        if (forwardKey != null && !forwardKey.isBlank()) {
            builder.defaultHeader(GatewayElevation.GATEWAY_TOKEN_HEADER, forwardKey);
        }
        return builder.build();
    }

    /**
     * The WebClient behind end-of-flow callbacks and change request applies. A fresh service token is minted for every
     * request (see {@link OutboundHttp#serviceToken}); a token minted once here would expire and every later callback
     * would be refused with a 401.
     */
    @Bean
    public WebClient callbackWebClient(JwtProperties jwtProperties,
                                       @org.springframework.beans.factory.annotation.Value("${workflow.http.connect-timeout-ms:3000}") long connectMs,
                                       @org.springframework.beans.factory.annotation.Value("${workflow.http.response-timeout-ms:10000}") long responseMs) {
        return WebClient.builder()
                .clientConnector(OutboundHttp.connector(Duration.ofMillis(connectMs), Duration.ofMillis(responseMs)))
                .filter(CorrelationIdPropagation.filter())
                .filter(OutboundHttp.serviceToken(jwtProperties.secret(), CommonConstants.SERVICE_SUBJECT))
                .build();
    }
}
