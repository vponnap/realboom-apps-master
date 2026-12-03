package com.rider.customerservice.rating.customerrating.adapter.out;

import com.rider.customerservice.rating.customerrating.domain.CustomerRating;
import com.rider.customerservice.rating.customerrating.domain.DuplicateCustomerRatingException;
import com.rider.customerservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Customer ratings by drivers: one per ride, and a rating of organization A is invisible to organization B. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.jdbc.time_zone=UTC"})
@Import(CustomerRatingRepositoryAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CustomerRatingRepositoryAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");

    @Autowired CustomerRatingRepositoryAdapter adapter;
    @Autowired JpaCustomerRatingByDriverRepository jpa;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        jpa.deleteAll();
    }

    private static void signInTo(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("drv-1", "DRIVER", tenantId), null, List.of()));
    }

    private static CustomerRating rating(String id, String tenantId, String rideId) {
        return new CustomerRating(id, tenantId, rideId, "cust-1", "drv-1", 4, "ok", NOW);
    }

    @Test
    void aRatingStoredInOrganizationAIsInvisibleToOrganizationB() {
        adapter.save(rating("id-a", "org-a", "ride-a"));

        signInTo("org-b");
        assertThat(adapter.findByRideId("ride-a")).isEmpty();

        signInTo("org-a");
        assertThat(adapter.findByRideId("ride-a")).get()
                .satisfies(found -> {
                    assertThat(found.customerId()).isEqualTo("cust-1");
                    assertThat(found.tenantId()).isEqualTo("org-a");
                    assertThat(found.createdAt()).isEqualTo(NOW);
                });
    }

    @Test
    void aSecondRatingOfTheSameRideIsRefusedByTheUniqueConstraint() {
        adapter.save(rating("id-1", "org-a", "ride-1"));

        assertThatThrownBy(() -> adapter.save(rating("id-2", "org-a", "ride-1")))
                .isInstanceOf(DuplicateCustomerRatingException.class);
        assertThat(adapter.existsForRide("ride-1")).isTrue();
        assertThat(adapter.existsForRide("ride-2")).isFalse();
        assertThat(jpa.count()).isEqualTo(1);
    }
}
