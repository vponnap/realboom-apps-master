package com.matrimonial.api.config;

import com.matrimonial.api.util.ServiceCallConstants;
import com.matrimonial.api.service.workflow.ServiceTokens;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

/** Wiring for calls to Rider_WorkflowService: a service-identity WebClient and its own resilient caller. */
@Configuration
public class WorkflowClientConfig {

    @Bean
    public WebClient workflowWebClient(WorkflowProperties properties, InternalServiceProperties internal) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        HttpClient http = HttpClient.create().responseTimeout(timeout);
        return WebClient.builder()
                .baseUrl(properties.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(http))
                .filter(CorrelationIdPropagation.filter())
                .filter(ServiceTokens.filter(internal.getWorkflowJwtSecret(), ServiceCallConstants.SERVICE_NAME))
                .build();
    }

    @Bean
    public ResilientCaller workflowResilientCaller(WorkflowProperties properties) {
        return new ResilientCaller("workflow",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS))));
    }
}
