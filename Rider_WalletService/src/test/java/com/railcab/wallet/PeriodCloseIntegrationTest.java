package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.model.PeriodClose;
import com.railcab.wallet.domain.port.PeriodCloseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Closing a period over HTTP on a real PostgreSQL: summary, ordering, reversal refused afterwards, private to the organization. */
class PeriodCloseIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private PeriodCloseRepository repository;

    private String day() {
        return clock.instant().atZone(ZoneOffset.UTC).toLocalDate().toString();
    }

    @Test
    void closingFreezesTheDayAndRefusesReversals() {
        String customer = newUser("cust");
        JsonNode journal = grant(customer, "MATRIMONY", "40");
        String posted = day();
        clock.advance(Duration.ofDays(1));

        JsonNode closed = ok(call("POST", BASE + "/admin/period-closes", bearer(adminToken()), Map.of("periodEnd", posted, "note", "month end")));
        assertThat(closed.get("periodEnd").asText()).isEqualTo(posted);
        assertThat(closed.get("summary").findValuesAsText("journalType")).contains("ADMIN_GRANT");

        assertThat(ok(call("GET", BASE + "/admin/period-closes", bearer(adminToken()), null)).findValuesAsText("periodEnd")).contains(posted);

        // the same day, or an earlier one, cannot be closed again
        error(call("POST", BASE + "/admin/period-closes", bearer(adminToken()), Map.of("periodEnd", posted)), 400, "VALIDATION_ERROR");
        // the day that is not over yet cannot be closed
        error(call("POST", BASE + "/admin/period-closes", bearer(adminToken()), Map.of("periodEnd", day())), 400, "VALIDATION_ERROR");

        // a posting of the closed period can no longer be reversed
        error(call("POST", BASE + "/admin/journals/" + journal.get("journalId").asText() + "/reverse", bearer(adminToken(), key()),
                Map.of("reason", "oops")), 409, "PERIOD_CLOSED");
    }

    @Test
    void anotherOrganizationDoesNotSeeTheClose() {
        repository.insert(new PeriodClose(UUID.randomUUID(), "org-a", LocalDate.of(2026, 1, 31), "u", clock.instant(), null, List.of()));
        assertThat(repository.list("org-a", 10)).hasSize(1);
        assertThat(repository.list("org-b", 10)).isEmpty();
        assertThat(repository.latestPeriodEnd("org-b")).isEmpty();
    }

    @Test
    void aMalformedDateIsRefused() {
        error(call("POST", BASE + "/admin/period-closes", bearer(adminToken()), Map.of("periodEnd", "31-01-2026")), 400, "VALIDATION_ERROR");
    }
}
