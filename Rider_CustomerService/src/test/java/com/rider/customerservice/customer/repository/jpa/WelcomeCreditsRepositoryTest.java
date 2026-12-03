package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.CustomerEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** The welcome-credits queue spans organizations (a job has no caller) and a grant takes a customer out of it. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(CustomerRepositoryImpl.class)
class WelcomeCreditsRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 31, 10, 0);

    @Autowired CustomerRepositoryImpl customers;

    private void customer(String id, String tenantId, LocalDateTime createdAt, LocalDateTime grantedAt) {
        customers.save(CustomerEntity.builder().id(id).tenantId(tenantId).createdAt(createdAt)
                .welcomeCreditsGrantedAt(grantedAt).build());
    }

    @Test
    void listsOnlyCustomersStillWaitingOldestFirstAcrossOrganizations() {
        customer("newer", "org-a", NOW.minusMinutes(1), null);
        customer("older", "org-b", NOW.minusMinutes(5), null);
        customer("beyond-limit", "org-a", NOW, null);
        customer("done", "org-a", NOW.minusDays(1), NOW);

        assertThat(customers.findAwaitingWelcomeCredits(2)).extracting(CustomerEntity::getId)
                .containsExactly("older", "newer");
    }

    @Test
    void aGrantLeavesTheQueue() {
        customer("c1", "org-a", NOW, null);

        customers.markWelcomeCreditsGranted("c1", NOW);

        assertThat(customers.findAwaitingWelcomeCredits(10)).isEmpty();
    }
}
