package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.application.AlertService;
import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.model.AlertStatus;
import com.railcab.wallet.domain.model.AlertType;
import com.railcab.wallet.domain.port.AlertNotifier;
import com.railcab.wallet.domain.port.AlertRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Alerts over HTTP and SQL on a real PostgreSQL: raised once, notified, acknowledged, and private to the organization. */
class AlertIntegrationTest extends AbstractWalletIntegrationTest {

    @MockitoBean
    private AlertNotifier notifier;
    @Autowired
    private AlertService alertService;
    @Autowired
    private AlertRepository alertRepository;

    private JsonNode list() {
        return ok(call("GET", BASE + "/admin/alerts", bearer(adminToken()), null));
    }

    private void configure(boolean enabled, String low, String large) {
        ok(call("PUT", BASE + "/admin/alerts/settings", bearer(adminToken()),
                Map.of("enabled", enabled, "recipients", List.of("ops@example.com"), "lowFloatThreshold", low, "largeTransferThreshold", large)));
    }

    @Test
    void lowFloatAndLargePostingsAreRaisedOnceNotifiedAndAcknowledged() {
        configure(true, "100", "1000");
        String agent = newUser("agent");
        clock.advance(Duration.ofMinutes(1));
        topUp(agent, "50");
        topUp(newUser("agent"), "5000");

        assertThat(alertService.scan()).isGreaterThanOrEqualTo(2);
        assertThat(alertService.scan()).as("the same situations are not raised twice").isZero();

        JsonNode all = list();
        int open = all.get("open").asInt();
        assertThat(open).isGreaterThanOrEqualTo(2);
        assertThat(all.get("alerts").findValuesAsText("type")).contains("LOW_FLOAT", "LARGE_TRANSFER");
        verify(notifier, times(open)).notify(any(), any());

        String id = all.get("alerts").get(0).get("id").asText();
        JsonNode done = ok(call("PUT", BASE + "/admin/alerts/" + id + "/acknowledgement", bearer(adminToken()), null));
        assertThat(done.get("status").asText()).isEqualTo("ACKNOWLEDGED");
        assertThat(list().get("open").asInt()).isEqualTo(open - 1);
    }

    private boolean notified(String agent) {
        for (JsonNode alert : list().get("alerts")) {
            if (agent.equals(alert.path("subjectRef").asText())) {
                return alert.get("notified").asBoolean();
            }
        }
        throw new AssertionError("no alert for " + agent);
    }

    @Test
    void anAlertWhoseNotificationFailedIsSentOnTheNextScan() {
        configure(true, "100", "100000");
        doThrow(new IllegalStateException("nms down")).when(notifier).notify(any(), any());
        String agent = newUser("agent");
        topUp(agent, "10");
        alertService.scan();
        assertThat(notified(agent)).isFalse();

        org.mockito.Mockito.reset(notifier);
        alertService.scan();
        assertThat(notified(agent)).isTrue();
    }

    @Test
    void switchedOffOrganizationsRaiseNothing() {
        configure(false, "100", "1000");
        topUp(newUser("agent"), "10");
        assertThat(alertService.scan()).isZero();
    }

    @Test
    void anotherOrganizationDoesNotSeeTheAlerts() {
        Alert alert = new Alert(UUID.randomUUID(), "org-a", AlertType.LOW_FLOAT, "k-" + UUID.randomUUID(), "MATRIMONY", "u1", null,
                "low", AlertStatus.OPEN, clock.instant(), null, null, null);
        assertThat(alertRepository.insert(alert)).isTrue();
        assertThat(alertRepository.list("org-a", null, 10)).hasSize(1);
        assertThat(alertRepository.list("org-b", null, 10)).isEmpty();
        assertThat(alertRepository.acknowledge("org-b", alert.id(), "x", clock.instant())).isFalse();
        assertThat(alertRepository.countOpen("org-b")).isZero();
    }

    @Test
    void settingsAreValidated() {
        error(call("PUT", BASE + "/admin/alerts/settings", bearer(adminToken()),
                Map.of("enabled", true, "recipients", List.of("not-an-email"), "lowFloatThreshold", "", "largeTransferThreshold", "")), 400, "VALIDATION_ERROR");
    }
}
