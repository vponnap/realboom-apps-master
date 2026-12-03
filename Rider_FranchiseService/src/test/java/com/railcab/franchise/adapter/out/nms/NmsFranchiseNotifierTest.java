package com.railcab.franchise.adapter.out.nms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.NmsProperties;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.UamAccess.ApplicationInfo;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** The mails: what NMS is sent (template variables and origin), what is escaped, and that a failure is dropped and never thrown. */
class NmsFranchiseNotifierTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<JsonNode> sent = new ArrayList<>();
    private final List<String> apiKeys = new ArrayList<>();
    private HttpStatus nmsAnswer = HttpStatus.OK;
    private final FakeUamAccess uam = new FakeUamAccess();
    private final List<Runnable> queued = new ArrayList<>();

    private NmsClient nmsClient(String apiKey) {
        ExchangeFunction exchange = request -> {
            apiKeys.add(String.valueOf(request.headers().getFirst("X-NMS-API-Key")));
            var out = new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
            request.writeTo(out, ExchangeStrategies.withDefaults()).block();
            try {
                sent.add(mapper.readTree(out.getBodyAsString().block()));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return Mono.just(ClientResponse.create(nmsAnswer).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body("{}").build());
        };
        ResilienceProperties resilience = new ResilienceProperties(2000, 1, 5, 20, 10, 50f, 1000);
        return new NmsClient(WebClient.builder().exchangeFunction(exchange),
                new NmsProperties("http://nms", apiKey, resilience, new NmsProperties.Executor(1, 1, 1)), new ResilientCaller("test-nms", resilience.toProfile()), mapper);
    }

    private NmsFranchiseNotifier notifier(String apiKey, Executor executor) {
        return new NmsFranchiseNotifier(nmsClient(apiKey), uam, new FranchiseSettings("RBM", 5, "O", "A", "INR", List.of(), "https://ops.example.com"), executor);
    }

    private Executor direct() {
        return Runnable::run;
    }

    private static FranchiseWelcome welcome(String email, List<String> apps) {
        return new FranchiseWelcome("org-a", "f1", "RBM-00001", "admin-1", "Asha", email, "9999", false, apps);
    }

    @Test
    void aWelcomeCarriesTheTemplateVariablesAndTheFullOrigin() {
        uam.applicationInfo.put("MATRIMONY", new ApplicationInfo("MATRIMONY", "Pasupu <Kumkuma>", "https://m.example/landing", "https://m.example"));
        MDC.put("correlationId", "corr-1");
        try {
            notifier("key-1", direct()).welcome(welcome("asha@x.co", List.of("MATRIMONY")));
        } finally {
            MDC.remove("correlationId");
        }

        JsonNode body = sent.get(0);
        assertThat(body.path("messageID").asText()).startsWith("franchise:FRANCHISE_WELCOME:");
        JsonNode request = body.path("requestObject");
        assertThat(request.path("event").asText()).isEqualTo("FRANCHISE_WELCOME");
        assertThat(request.path("toEmail").get(0).asText()).isEqualTo("asha@x.co");
        assertThat(request.path("toPhone").asText()).isEqualTo("9999");
        assertThat(request.path("sourceService").asText()).isEqualTo("franchise");
        assertThat(request.path("eventCode").asText()).isEqualTo("FRANCHISE_WELCOME");
        assertThat(request.path("tenantId").asText()).isEqualTo("org-a");
        assertThat(request.path("triggeringUserId").asText()).isEqualTo("admin-1");
        assertThat(request.path("entityType").asText()).isEqualTo("FRANCHISE");
        assertThat(request.path("entityId").asText()).isEqualTo("f1");
        assertThat(request.path("correlationId").asText()).isEqualTo("corr-1");
        JsonNode variables = request.path("variables");
        assertThat(variables.path("personName").asText()).isEqualTo("Asha");
        assertThat(variables.path("roleLabel").asText()).isEqualTo("agent");
        assertThat(variables.path("franchiseCode").asText()).isEqualTo("RBM-00001");
        assertThat(variables.path("portalUrl").asText()).isEqualTo("https://ops.example.com");
        assertThat(variables.path("applications").asText()).isEqualTo("<a href=\"https://m.example/landing\">Pasupu &lt;Kumkuma&gt;</a>");
        assertThat(variables.path("signInDetails").asText()).contains("Your username is asha@x.co").doesNotContain("password:");
        assertThat(apiKeys).containsExactly("key-1");
    }

    @Test
    void theOwnerIsCalledOwnerAndAnApplicationWithoutASafeAddressIsPlainText() {
        uam.applicationInfo.put("RIDE", new ApplicationInfo("RIDE", "Ride", "javascript:alert(1)", " "));
        uam.applicationInfo.put("FOOD", new ApplicationInfo("FOOD", "Food", " ", "http://f.example"));

        notifier("", direct()).welcome(new FranchiseWelcome("org-a", "f1", "RBM-00001", "admin", "Owner", "o@x.co", null, true, List.of("RIDE", "FOOD", "OTHER")));

        JsonNode request = sent.get(0).path("requestObject");
        assertThat(request.path("variables").path("roleLabel").asText()).isEqualTo("owner");
        assertThat(request.path("variables").path("applications").asText()).isEqualTo("Ride, <a href=\"http://f.example\">Food</a>, OTHER");
        assertThat(request.path("toPhone").isNull()).isTrue();
        assertThat(apiKeys).containsExactly("null");
    }

    @Test
    void anApplicationUamCannotDescribeRightNowIsListedByItsCodeAndTheMailStillGoes() {
        uam.down = true;

        notifier("", direct()).welcome(welcome("asha@x.co", List.of("MATRIMONY")));

        assertThat(sent.get(0).path("requestObject").path("variables").path("applications").asText()).isEqualTo("MATRIMONY");
    }

    @Test
    void aWelcomeWithoutAnEmailSendsNothing() {
        notifier("", direct()).welcome(welcome(" ", List.of("MATRIMONY")));
        notifier("", direct()).welcome(welcome(null, List.of("MATRIMONY")));

        assertThat(sent).isEmpty();
    }

    @Test
    void theMailIsQueuedNotSentOnTheCallersThread() {
        notifier("", queued::add).welcome(welcome("asha@x.co", List.of("MATRIMONY")));

        assertThat(sent).isEmpty();
        assertThat(queued).hasSize(1);
        queued.get(0).run();
        assertThat(sent).hasSize(1);
    }

    @Test
    void aFullQueueDropsTheMailWithoutAnError() {
        Executor full = r -> {
            throw new RejectedExecutionException("full");
        };

        notifier("", full).welcome(welcome("asha@x.co", List.of("MATRIMONY")));

        assertThat(sent).isEmpty();
    }

    @Test
    void aMailNmsRefusesIsDroppedAndNeverThrown() {
        nmsAnswer = HttpStatus.INTERNAL_SERVER_ERROR;

        notifier("", direct()).welcome(welcome("asha@x.co", List.of("MATRIMONY")));

        assertThat(sent).hasSize(1);
    }

    @Test
    void theMoreAgentsRequestGoesToTheOrganizationsSupportEmailWithTheApplicationName() {
        uam.supportEmails.put("org-a", "help@x.co");
        uam.applicationInfo.put("MATRIMONY", new ApplicationInfo("MATRIMONY", "Matrimony", null, null));

        boolean told = notifier("", direct()).moreAgentsRequested(new MoreAgentsRequest("org-a", "f1", "RBM-00001", "owner-1", "MATRIMONY", "Owner",
                "o@x.co", 5, 20, null));

        assertThat(told).isTrue();
        JsonNode request = sent.get(0).path("requestObject");
        assertThat(request.path("event").asText()).isEqualTo("FRANCHISE_AGENT_REQUEST");
        assertThat(request.path("toEmail").get(0).asText()).isEqualTo("help@x.co");
        assertThat(request.path("triggeringUserId").asText()).isEqualTo("owner-1");
        assertThat(request.path("entityId").asText()).isEqualTo("f1");
        JsonNode variables = request.path("variables");
        assertThat(variables.path("applicationName").asText()).isEqualTo("Matrimony");
        assertThat(variables.path("requestedAgents").asText()).isEqualTo("5");
        assertThat(variables.path("currentLimit").asText()).isEqualTo("20");
        assertThat(variables.path("note").asText()).isEmpty();
        assertThat(variables.path("ownerEmail").asText()).isEqualTo("o@x.co");
    }

    @Test
    void withNoSupportEmailThereIsNobodyToTellAndNothingIsSent() {
        boolean told = notifier("", direct()).moreAgentsRequested(new MoreAgentsRequest("org-a", "f1", "C", "u", "RIDE", "O", "e", 1, 1, "n"));

        assertThat(told).isFalse();
        assertThat(sent).isEmpty();
    }

    @Test
    void aSignInPageThatIsNotAWebAddressStopsTheServiceAtStartUp() {
        assertThatThrownBy(() -> new NmsFranchiseNotifier(nmsClient(""), uam, new FranchiseSettings("R", 5, "O", "A", "INR", List.of(), "javascript:x"), Runnable::run))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("franchise.portal-url");
        assertThat(NmsFranchiseNotifier.isWebAddress("HTTPS://x")).isTrue();
        assertThat(NmsFranchiseNotifier.isWebAddress(null)).isFalse();
    }

    @SuppressWarnings("unused")
    private ClientRequest unused;
}
