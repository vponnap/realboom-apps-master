package com.railcab.franchise.adapter.out.nms;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.NmsProperties;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.UamAccess.ApplicationInfo;
import com.railcab.franchise.domain.demand.DemandAlertNotifier.DemandAlert;
import com.railcab.franchise.domain.demand.DemandAlertRule;
import com.railcab.franchise.domain.demand.DemandAlertStore.HotPlace;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** The demand alert as NMS gets it: template variables, recipients and origin; a full queue drops it without an error. */
class NmsDemandAlertNotifierTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<JsonNode> sent = new ArrayList<>();
    private final FakeUamAccess uam = new FakeUamAccess();

    private NmsDemandAlertNotifier notifier(Executor executor) {
        ExchangeFunction exchange = request -> {
            var out = new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
            request.writeTo(out, ExchangeStrategies.withDefaults()).block();
            try {
                sent.add(mapper.readTree(out.getBodyAsString().block()));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body("{}").build());
        };
        ResilienceProperties resilience = new ResilienceProperties(2000, 1, 5, 20, 10, 50f, 1000);
        NmsClient client = new NmsClient(WebClient.builder().exchangeFunction(exchange),
                new NmsProperties("http://nms", null, resilience, new NmsProperties.Executor(1, 1, 1)),
                new ResilientCaller("test-nms", resilience.toProfile()), mapper);
        return new NmsDemandAlertNotifier(client, uam, new FranchiseSettings("RBM", 5, "O", "A", "INR", List.of(), "https://ops.example.com/"), executor);
    }

    private static DemandAlert alert() {
        return new DemandAlert("org-a", new HotPlace("loc-1", "NZ-AP-KR", "Nuzvid", "TOWN", "RIDE", 27),
                new DemandAlertRule(25, 30, 30, List.of()), List.of("plan@a.co", "help@a.co"));
    }

    @Test
    void theAlertCarriesThePlaceTheVotesTheRuleAndItsOrigin() {
        uam.applicationInfo.put("RIDE", new ApplicationInfo("RIDE", "White Ride", null, null));

        notifier(Runnable::run).thresholdReached(alert());

        JsonNode request = sent.get(0).path("requestObject");
        assertThat(sent.get(0).path("messageID").asText()).startsWith("franchise:FRANCHISE_DEMAND_THRESHOLD:");
        assertThat(request.path("event").asText()).isEqualTo("FRANCHISE_DEMAND_THRESHOLD");
        assertThat(request.path("toEmail")).extracting(JsonNode::asText).containsExactly("plan@a.co", "help@a.co");
        assertThat(request.path("sourceService").asText()).isEqualTo("franchise");
        assertThat(request.path("tenantId").asText()).isEqualTo("org-a");
        assertThat(request.path("entityType").asText()).isEqualTo("LOCATION");
        assertThat(request.path("entityId").asText()).isEqualTo("loc-1");
        JsonNode variables = request.path("variables");
        assertThat(variables.path("placeName").asText()).isEqualTo("Nuzvid");
        assertThat(variables.path("placeCode").asText()).isEqualTo("NZ-AP-KR");
        assertThat(variables.path("placeType").asText()).isEqualTo("TOWN");
        assertThat(variables.path("applicationName").asText()).isEqualTo("White Ride");
        assertThat(variables.path("votes").asText()).isEqualTo("27");
        assertThat(variables.path("windowDays").asText()).isEqualTo("30");
        assertThat(variables.path("threshold").asText()).isEqualTo("25");
        assertThat(variables.path("portalUrl").asText()).isEqualTo("https://ops.example.com/access-management/franchise-demand");
    }

    @Test
    void anApplicationUamCannotDescribeIsNamedByItsCode() {
        notifier(Runnable::run).thresholdReached(alert());

        assertThat(sent.get(0).path("requestObject").path("variables").path("applicationName").asText()).isEqualTo("RIDE");
    }

    @Test
    void aFullQueueDropsTheAlertWithoutAnError() {
        notifier(r -> {
            throw new RejectedExecutionException("full");
        }).thresholdReached(alert());

        assertThat(sent).isEmpty();
    }
}
