package com.rider.dispatchservice.driver.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.FranchiseServiceClient;
import com.rider.dispatchservice.client.dto.FranchiseSubscriptionStatus;
import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.model.DriverSubscriptionGateEntity;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverSubscriptionGateRepository;
import com.rider.dispatchservice.shared.exception.GoOnlineRefusedException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The go-online subscription check (D11): required and inactive is refused with a code, the answer is reused for a minute, and when
 * Franchise is down only a driver whose last known answer let them work goes online.
 */
class DriverSubscriptionGateTest {

    private static final Instant NOW = Instant.parse("2026-11-01T08:00:00Z");

    private final FranchiseServiceClient franchise = mock(FranchiseServiceClient.class);
    private final InMemoryAnswers answers = new InMemoryAnswers();
    private DriverSubscriptionGate gate;

    @BeforeEach
    void setUp() {
        gate = new DriverSubscriptionGate(franchise, answers, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(1));
    }

    private static DriverEntity driver(String tenant) {
        DriverEntity driver = new DriverEntity();
        driver.setId("drv-1");
        driver.setTenantId(tenant);
        return driver;
    }

    private void lastAnswer(boolean required, boolean active, String reason, Instant checkedAt) {
        DriverSubscriptionGateEntity row = new DriverSubscriptionGateEntity();
        row.setDriverId("drv-1");
        row.setTenantId("org-a");
        row.setRequired(required);
        row.setActive(active);
        row.setBlockedReason(reason);
        row.setCheckedAt(checkedAt);
        answers.save(row);
    }

    private static void refusedWith(Runnable call, String code, HttpStatus status) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(GoOnlineRefusedException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(code);
            assertThat(e.getStatus()).isEqualTo(status);
        });
    }

    @Test
    void anActiveDriverGoesOnlineAndTheAnswerIsKept() {
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenReturn(new FranchiseSubscriptionStatus(true, true, NOW.plusSeconds(3600), null));

        gate.checkGoOnline(driver("org-a"));

        DriverSubscriptionGateEntity kept = answers.find("drv-1", "org-a").orElseThrow();
        assertThat(kept.isActive()).isTrue();
        assertThat(kept.getCheckedAt()).isEqualTo(NOW);
        assertThat(kept.getValidUntil()).isEqualTo(NOW.plusSeconds(3600));
    }

    @Test
    void anOrganizationWithoutPlansIsNotStopped() {
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenReturn(new FranchiseSubscriptionStatus(false, false, null, "NO_SUBSCRIPTION"));

        assertThatCode(() -> gate.checkGoOnline(driver("org-a"))).doesNotThrowAnyException();
    }

    @Test
    void aDriverWithoutASubscriptionIsAskedToSubscribe() {
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenReturn(new FranchiseSubscriptionStatus(true, false, null, "NO_SUBSCRIPTION"));

        refusedWith(() -> gate.checkGoOnline(driver("org-a")), "SUBSCRIPTION_REQUIRED", HttpStatus.CONFLICT);
    }

    @Test
    void aDriverBlockedByDuesIsToldToPayThem() {
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenReturn(new FranchiseSubscriptionStatus(true, false, null, "DUES_LIMIT"));

        refusedWith(() -> gate.checkGoOnline(driver("org-a")), "SUBSCRIPTION_BLOCKED_DUES", HttpStatus.CONFLICT);
    }

    @Test
    void aFreshAnswerIsReusedWithoutAskingAgain() {
        lastAnswer(true, false, "EXPIRED", NOW.minusSeconds(30));

        refusedWith(() -> gate.checkGoOnline(driver("org-a")), "SUBSCRIPTION_REQUIRED", HttpStatus.CONFLICT);
        verifyNoInteractions(franchise);
    }

    @Test
    void aStaleAnswerIsRefreshed() {
        lastAnswer(true, false, "EXPIRED", NOW.minusSeconds(120));
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenReturn(new FranchiseSubscriptionStatus(true, true, null, null));

        gate.checkGoOnline(driver("org-a"));

        verify(franchise, times(1)).subscriptionStatus("drv-1", "org-a");
        assertThat(answers.find("drv-1", "org-a").orElseThrow().isActive()).isTrue();
    }

    @Test
    void whenFranchiseIsDownALastActiveAnswerLetsTheDriverGoOnline() {
        lastAnswer(true, true, null, NOW.minusSeconds(3600));
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenThrow(down());

        assertThatCode(() -> gate.checkGoOnline(driver("org-a"))).doesNotThrowAnyException();
    }

    @Test
    void whenFranchiseIsDownADriverNeverCheckedGoesOnlineSoAnOutageDoesNotStopEveryone() {
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenThrow(down());

        assertThatCode(() -> gate.checkGoOnline(driver("org-a"))).doesNotThrowAnyException();
        assertThat(answers.find("drv-1", "org-a")).as("nothing is remembered from an outage").isEmpty();
    }

    @Test
    void whenFranchiseIsDownALastRefusingAnswerAsksTheDriverToRetry() {
        lastAnswer(true, false, "EXPIRED", NOW.minusSeconds(3600));
        when(franchise.subscriptionStatus("drv-1", "org-a")).thenThrow(down());

        refusedWith(() -> gate.checkGoOnline(driver("org-a")), "SUBSCRIPTION_CHECK_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void anAnswerKeptForAnotherOrganizationIsNotUsed() {
        lastAnswer(true, false, "EXPIRED", NOW.minusSeconds(3600));
        when(franchise.subscriptionStatus("drv-1", "org-b")).thenThrow(down());

        assertThatCode(() -> gate.checkGoOnline(driver("org-b"))).as("org-a's refusal does not count in org-b").doesNotThrowAnyException();
    }

    @Test
    void aDriverWithoutAnOrganizationIsNotChecked() {
        gate.checkGoOnline(driver(null));
        gate.checkGoOnline(driver(" "));

        verifyNoInteractions(franchise);
    }

    @Test
    void onlyGoingOnlineFromOfflineIsChecked() {
        DriverRepository drivers = mock(DriverRepository.class);
        DriverProfileService profiles = mock(DriverProfileService.class);
        DriverSubscriptionGate checks = mock(DriverSubscriptionGate.class);
        DriverStatusChangeService service = new DriverStatusChangeService(drivers, profiles, checks);
        DriverEntity offline = driver("org-a");
        offline.setIsDriverOnline(false);
        DriverEntity online = driver("org-a");
        online.setId("drv-2");
        online.setIsDriverOnline(true);
        when(drivers.findById("drv-1")).thenReturn(Optional.of(offline));
        when(drivers.findById("drv-2")).thenReturn(Optional.of(online));
        when(profiles.updateStatus(any(), any())).thenReturn(DriverResponse.builder().id("x").build());

        service.change("drv-1", DriverStatus.OFFLINE);
        verify(checks, never()).checkGoOnline(any());
        service.change("drv-2", DriverStatus.AVAILABLE);
        verify(checks, never()).checkGoOnline(any());
        service.change("drv-1", DriverStatus.AVAILABLE);
        verify(checks).checkGoOnline(offline);
        verify(profiles).updateStatus("drv-1", DriverStatus.AVAILABLE);

        org.mockito.Mockito.doThrow(new GoOnlineRefusedException("SUBSCRIPTION_REQUIRED", "m", HttpStatus.CONFLICT)).when(checks).checkGoOnline(offline);
        assertThatThrownBy(() -> service.change("drv-1", DriverStatus.AVAILABLE)).isInstanceOf(GoOnlineRefusedException.class);
        verify(profiles, times(1)).updateStatus("drv-1", DriverStatus.AVAILABLE);
        assertThatThrownBy(() -> service.change("nobody", DriverStatus.AVAILABLE)).isInstanceOf(NotFoundException.class);
    }

    private static DownstreamUnavailableException down() {
        return new DownstreamUnavailableException("franchise-service", DownstreamUnavailableException.Reason.FAILED, null);
    }

    /** The answers table in memory, with the adapter's organization filter. */
    private static final class InMemoryAnswers implements DriverSubscriptionGateRepository {
        private final Map<String, DriverSubscriptionGateEntity> rows = new HashMap<>();

        @Override
        public Optional<DriverSubscriptionGateEntity> find(String driverId, String tenantId) {
            return Optional.ofNullable(rows.get(driverId)).filter(r -> r.getTenantId().equals(tenantId));
        }

        @Override
        public DriverSubscriptionGateEntity save(DriverSubscriptionGateEntity answer) {
            rows.put(answer.getDriverId(), answer);
            return answer;
        }
    }
}
