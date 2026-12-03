package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.InternalServiceAuthenticationFilter;
import com.matrimonial.api.config.InternalServiceConstants;
import com.matrimonial.api.config.WorkflowProperties;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** The matrimony side of the workflow link: starting a flow, being called back, and who may call back. */
class WorkflowIntegrationTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    // ---- starting a flow -------------------------------------------------------------------

    private WebClientWorkflowClient clientAnswering(HttpStatus status, String body, AtomicReference<ClientRequest> seen) {
        WebClient webClient = WebClient.builder().baseUrl("http://workflow.test")
                .filter(ServiceTokens.filter(SECRET, "matrimonial-api"))
                .exchangeFunction(request -> {
                    seen.set(request);
                    return Mono.just(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE).body(body).build());
                }).build();
        WorkflowProperties properties = new WorkflowProperties();
        properties.setCallbackBaseUrl("http://matrimony.test");
        ResilientCaller caller = new ResilientCaller("workflow-test",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1));
        return new WebClientWorkflowClient(webClient, caller, properties);
    }

    @Test
    void startingAFlowPostsTheSubjectAndTheCallbackAddressWithAServiceToken() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        WebClientWorkflowClient client = clientAnswering(HttpStatus.CREATED,
                "{\"status\":true,\"object\":{\"instanceId\":\"inst-9\"}}", seen);

        String id = client.start("matrimony-profile-review", "PROFILE_REVIEW", "p-1", Map.of("name", "Asha"));

        assertThat(id).isEqualTo("inst-9");
        ClientRequest request = seen.get();
        assertThat(request.url().toString()).isEqualTo("http://workflow.test/api/v1/workflow/processes/matrimony-profile-review/instances");
        assertThat(request.headers().getFirst(HttpHeaders.AUTHORIZATION)).startsWith("Bearer ");
    }

    @Test
    void aWorkflowOutageSurfacesAsDownstreamUnavailableNotAnEmptyResult() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        WebClientWorkflowClient client = clientAnswering(HttpStatus.SERVICE_UNAVAILABLE, "{}", seen);

        assertThatThrownBy(() -> client.start("matrimony-profile-review", "PROFILE_REVIEW", "p-1", Map.of()))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void anAnswerWithoutAnInstanceIdIsAnError() {
        WebClientWorkflowClient client = clientAnswering(HttpStatus.CREATED, "{\"status\":true,\"object\":{}}", new AtomicReference<>());

        assertThatThrownBy(() -> client.start("k", "T", "1", null)).isInstanceOf(IllegalStateException.class);
    }

    // ---- who may call back -----------------------------------------------------------------

    private void run(InternalServiceAuthenticationFilter filter, String authorization) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) {
            request.addHeader(HttpHeaders.AUTHORIZATION, authorization);
        }
        filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class));
    }

    @Test
    void aWorkflowServiceTokenSignedWithThePlatformSecretIsAccepted() throws Exception {
        run(new InternalServiceAuthenticationFilter("", SECRET), "Bearer " + ServiceTokens.mint(SECRET, "rider-workflow-service"));

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly(InternalServiceConstants.SERVICE_AUTHORITY);
    }

    @Test
    void aTokenSignedWithAnotherSecretOrWithoutTheServiceRoleOrBlankConfigIsRefused() throws Exception {
        String foreign = ServiceTokens.mint("ffffffffffffffffffffffffffffffffffffffffffffffff", "x");
        run(new InternalServiceAuthenticationFilter("", SECRET), "Bearer " + foreign);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        run(new InternalServiceAuthenticationFilter("", SECRET), "Bearer not-a-jwt");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        run(new InternalServiceAuthenticationFilter("", ""), "Bearer " + ServiceTokens.mint(SECRET, "x"));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    // ---- applying decisions ----------------------------------------------------------------

    private static WorkflowDecisionHandler handler(String type, List<WorkflowDecision> applied) {
        return new WorkflowDecisionHandler() {
            @Override
            public String subjectType() {
                return type;
            }

            @Override
            public void apply(WorkflowDecision decision) {
                applied.add(decision);
            }
        };
    }

    @Test
    void aDecisionGoesToTheHandlerOfItsSubjectTypeAndAnUnknownOneIsReported() {
        List<WorkflowDecision> applied = new java.util.ArrayList<>();
        WorkflowDecisionDispatcher dispatcher = new WorkflowDecisionDispatcher(List.of(handler("PROFILE_REVIEW", applied)));
        WorkflowDecision approved = new WorkflowDecision("i-1", "PROFILE_REVIEW", "p-1", "APPROVED", null);

        assertThat(dispatcher.dispatch(approved)).isTrue();
        assertThat(applied).containsExactly(approved);
        assertThat(dispatcher.dispatch(new WorkflowDecision("i-2", "SOMETHING_ELSE", "x", "APPROVED", null))).isFalse();
        assertThat(dispatcher.dispatch(new WorkflowDecision("i-3", null, "x", "APPROVED", null))).isFalse();
        assertThat(approved.variables()).isEmpty();
    }

    @Test
    void twoHandlersForOneSubjectTypeIsAStartupError() {
        List<WorkflowDecision> sink = new java.util.ArrayList<>();
        assertThatThrownBy(() -> new WorkflowDecisionDispatcher(List.of(handler("A", sink), handler("A", sink))))
                .isInstanceOf(IllegalStateException.class);
    }
}
