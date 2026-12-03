package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverSubscriptionGateEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** The last subscription answer per driver: stored and replaced in place, and never read for another organization. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(DriverSubscriptionGateRepositoryImpl.class)
class DriverSubscriptionGateRepositoryTest {

    @Autowired DriverSubscriptionGateRepositoryImpl answers;

    private static DriverSubscriptionGateEntity answer(boolean active, Instant at) {
        DriverSubscriptionGateEntity row = new DriverSubscriptionGateEntity();
        row.setDriverId("drv-1");
        row.setTenantId("org-a");
        row.setRequired(true);
        row.setActive(active);
        row.setBlockedReason(active ? null : "EXPIRED");
        row.setCheckedAt(at);
        return row;
    }

    @Test
    void theLastAnswerIsKeptPerDriverInTheirOrganization() {
        answers.save(answer(false, Instant.parse("2026-11-01T08:00:00Z")));
        answers.save(answer(true, Instant.parse("2026-11-01T09:00:00Z")));

        DriverSubscriptionGateEntity kept = answers.find("drv-1", "org-a").orElseThrow();
        assertThat(kept.isActive()).isTrue();
        assertThat(kept.allowsWork()).isTrue();
        assertThat(kept.getCheckedAt()).isEqualTo(Instant.parse("2026-11-01T09:00:00Z"));
        assertThat(answers.find("drv-1", "org-b")).isEmpty();
        assertThat(answers.find("drv-2", "org-a")).isEmpty();
    }
}
