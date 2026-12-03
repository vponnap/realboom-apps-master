package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Another organization's drivers and offer history are invisible; unowned (legacy) rows stay visible. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({DriverRepositoryImpl.class, DriverRideRequestEventRepositoryImpl.class})
class TenantScopedDriverRepositoriesTest {

    @Autowired DriverRepositoryImpl drivers;
    @Autowired DriverRideRequestEventRepositoryImpl events;

    @BeforeEach
    void seed() {
        SecurityContextHolder.clearContext();
        drivers.save(driver("a1", "org-a", "111"));
        drivers.save(driver("b1", "org-b", "222"));
        drivers.save(driver("legacy", null, "333"));
        events.save(event("ea", "org-a", "d"));
        events.save(event("eb", "org-b", "d2"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static DriverEntity driver(String id, String tenant, String phone) {
        return DriverEntity.builder().id(id).name("Driver " + id).phoneNumber(phone).tenantId(tenant)
                .status(DriverStatus.OFFLINE).isDriverOnline(false).createdAt(LocalDateTime.now()).build();
    }

    private static DriverRideRequestEventEntity event(String id, String tenant, String driverId) {
        return DriverRideRequestEventEntity.builder().id(id).rideId("ride").driverId(driverId)
                .eventType(RideRequestEventType.OFFERED).tenantId(tenant).createdAt(LocalDateTime.now()).build();
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void anOrganizationSeesItsOwnDriversAndLegacyOnesInListsCountsAndSummaries() {
        as(new AuthPrincipal("admin", "SERVICE", "org-a"));

        assertThat(drivers.findById("a1")).isPresent();
        assertThat(drivers.findById("legacy")).isPresent();
        assertThat(drivers.findById("b1")).isEmpty();
        assertThat(drivers.findByPhoneNumber("222")).isEmpty();
        assertThat(drivers.findByPhoneNumberIn(List.of("111", "222", "333"))).extracting(DriverEntity::getId)
                .containsExactlyInAnyOrder("a1", "legacy");
        assertThat(drivers.findAllById(List.of("a1", "b1"))).extracting(DriverEntity::getId).containsExactly("a1");
        assertThat(drivers.count()).isEqualTo(2);
        assertThat(drivers.search("driver", PageRequest.of(0, 10)).getContent()).extracting(DriverEntity::getId)
                .containsExactlyInAnyOrder("a1", "legacy");
        assertThat(drivers.search(null, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(drivers.countByCreatedAtWithin(LocalDateTime.now().minusDays(1), null)).isEqualTo(2);
        assertThat(totalOf(drivers.countGroupByStatus())).isEqualTo(2);
    }

    @Test
    void aUserWithoutAnOrganizationSeesOnlyLegacyDrivers() {
        as(new AuthPrincipal("u", "DRIVER"));

        assertThat(drivers.findById("a1")).isEmpty();
        assertThat(drivers.findById("legacy")).isPresent();
        assertThat(drivers.count()).isEqualTo(1);
        assertThat(totalOf(drivers.countGroupByStatus())).isEqualTo(1);
    }

    @Test
    void aBackendServiceWithoutOrganizationAndBackgroundWorkSeeEverything() {
        as(new AuthPrincipal("internal-service", "SERVICE"));
        assertThat(drivers.count()).isEqualTo(3);
        assertThat(totalOf(drivers.countGroupByStatus())).isEqualTo(3);

        SecurityContextHolder.clearContext();
        assertThat(drivers.findById("b1")).isPresent();
        assertThat(events.findByRideIdOrderByCreatedAtAsc("ride")).hasSize(2);
    }

    @Test
    void offerHistoryOfAnotherOrganizationIsInvisible() {
        as(new AuthPrincipal("d", "DRIVER", "org-a"));

        assertThat(events.findByRideIdOrderByCreatedAtAsc("ride")).extracting(DriverRideRequestEventEntity::getId)
                .containsExactly("ea");
        assertThat(events.findByRideIdAndDriverIdOrderByCreatedAtDesc("ride", "d")).hasSize(1);
        assertThat(events.findFirstByRideIdAndDriverIdAndEventTypeOrderByCreatedAtDesc(
                "ride", "d", RideRequestEventType.OFFERED)).isPresent();
    }

    private static long totalOf(List<Object[]> rows) {
        Map<String, Long> byStatus = rows.stream()
                .collect(Collectors.toMap(row -> String.valueOf(row[0]), row -> ((Number) row[1]).longValue(), Long::sum));
        return byStatus.values().stream().mapToLong(Long::longValue).sum();
    }
}
