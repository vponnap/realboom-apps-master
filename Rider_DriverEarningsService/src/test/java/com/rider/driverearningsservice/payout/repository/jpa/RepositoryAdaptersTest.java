package com.rider.driverearningsservice.payout.repository.jpa;

import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The payout adapter hides other organizations' rows and passes the caller's scope to the SQL filter. */
class RepositoryAdaptersTest {

    private final JpaDriverPayoutRepository jpa = mock(JpaDriverPayoutRepository.class);
    private final DriverPayoutRepositoryImpl repo = new DriverPayoutRepositoryImpl(jpa);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void as(AuthPrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of()));
    }

    @Test
    void saveDelegates() {
        DriverPayoutEntity e = DriverPayoutEntity.builder().id("p1").build();
        when(jpa.save(e)).thenReturn(e);
        assertThat(repo.save(e)).isSameAs(e);
    }

    @Test
    void existsPassesOrganizationScopeToTheQuery() {
        as(new AuthPrincipal("d1", "DRIVER", "org-a"));
        when(jpa.existsByDriverIdAndStatus("d1", "PENDING", false, "org-a")).thenReturn(true);
        assertThat(repo.existsByDriverIdAndStatus("d1", "PENDING")).isTrue();
        verify(jpa).existsByDriverIdAndStatus("d1", "PENDING", false, "org-a");
    }

    @Test
    void serviceCallerIsUnrestricted() {
        as(new AuthPrincipal("svc", "SERVICE"));
        when(jpa.sumCompletedAmountByDriverId("d1", true, null)).thenReturn(new BigDecimal("42.00"));
        assertThat(repo.sumCompletedAmountByDriverId("d1")).isEqualByComparingTo("42.00");
    }

    @Test
    void historyFiltersOutOtherOrganizations() {
        as(new AuthPrincipal("d1", "DRIVER", "org-a"));
        when(jpa.findTop50ByDriverIdOrderByRequestedAtDesc("d1")).thenReturn(List.of(
                DriverPayoutEntity.builder().id("mine").tenantId("org-a").build(),
                DriverPayoutEntity.builder().id("legacy").build(),
                DriverPayoutEntity.builder().id("other").tenantId("org-b").build()));

        assertThat(repo.findTop50ByDriverIdOrderByRequestedAtDesc("d1"))
                .extracting(DriverPayoutEntity::getId).containsExactly("mine", "legacy");
    }
}
