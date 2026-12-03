package com.rider.driverearningsservice.incentive.repository.jpa;

import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;
import com.rider.driverearningsservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IncentiveRepositoryAdapterTest {

    private final JpaDriverIncentiveRepository jpa = mock(JpaDriverIncentiveRepository.class);
    private final DriverIncentiveRepositoryImpl repo = new DriverIncentiveRepositoryImpl(jpa);
    private final LocalDate week = LocalDate.of(2026, 1, 5);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void as(AuthPrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of()));
    }

    private static DriverIncentiveEntity inc(String id, String tenant) {
        return DriverIncentiveEntity.builder().id(id).tenantId(tenant).build();
    }

    @Test
    void saveDelegates() {
        DriverIncentiveEntity e = inc("i1", "org-a");
        when(jpa.save(e)).thenReturn(e);
        assertThat(repo.save(e)).isSameAs(e);
    }

    @Test
    void findByDriverHidesOtherOrganizations() {
        as(new AuthPrincipal("d1", "DRIVER", "org-a"));
        when(jpa.findByDriverId("d1")).thenReturn(List.of(inc("mine", "org-a"), inc("legacy", null), inc("other", "org-b")));
        assertThat(repo.findByDriverId("d1")).extracting(DriverIncentiveEntity::getId).containsExactly("mine", "legacy");
    }

    @Test
    void findByWeekHidesOtherOrganizations() {
        as(new AuthPrincipal("d1", "DRIVER", "org-a"));
        when(jpa.findByDriverIdAndWeekStartDate("d1", week)).thenReturn(List.of(inc("other", "org-b"), inc("mine", "org-a")));
        assertThat(repo.findByDriverIdAndWeekStartDate("d1", week))
                .extracting(DriverIncentiveEntity::getId).containsExactly("mine");
    }

    @Test
    void serviceCallerSeesEveryOrganization() {
        as(new AuthPrincipal("svc", "SERVICE"));
        when(jpa.findByDriverId("d1")).thenReturn(List.of(inc("a", "org-a"), inc("b", "org-b")));
        assertThat(repo.findByDriverId("d1")).hasSize(2);
    }

    @Test
    void userWithoutOrganizationSeesOnlyUnownedRecords() {
        as(new AuthPrincipal("d1", "DRIVER"));
        when(jpa.findByDriverId("d1")).thenReturn(List.of(inc("a", "org-a"), inc("legacy", null)));
        assertThat(repo.findByDriverId("d1")).extracting(DriverIncentiveEntity::getId).containsExactly("legacy");
    }
}
