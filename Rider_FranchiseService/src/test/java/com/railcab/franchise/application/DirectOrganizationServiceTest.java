package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.resilient.DownstreamUnavailableException;

/** The DIRECT notice of the franchise screens: only for an organization that is DIRECT today with an active franchise, never failing a list. */
class DirectOrganizationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-09T06:00:00Z");

    private final UamAccess uam = mock(UamAccess.class);
    private final MovableClock clock = new MovableClock(NOW);
    private final DirectOrganizationService service = new DirectOrganizationService(uam, clock);

    private static FranchiseView franchise(String status) {
        return FranchiseView.of("f-" + status, "RBM-" + status, "RBM-" + status, "owner", status, List.of());
    }

    private static final List<FranchiseView> ONE_ACTIVE = List.of(franchise(FranchiseConstants.STATUS_ACTIVE));

    @Test
    void anActiveFranchiseInADirectOrganizationIsReported() {
        when(uam.operatingModel("org-a")).thenReturn("DIRECT");

        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).isTrue();
    }

    @Test
    void franchiseAndHybridOrganizationsAreNotReportedAndAnUnknownAnswerCountsAsDirect() {
        when(uam.operatingModel("org-f")).thenReturn("FRANCHISE");
        when(uam.operatingModel("org-h")).thenReturn("hybrid");
        when(uam.operatingModel("org-x")).thenReturn("SOMETHING_NEW");

        assertThat(service.directWithActiveFranchises("org-f", ONE_ACTIVE)).isFalse();
        assertThat(service.directWithActiveFranchises("org-h", ONE_ACTIVE)).isFalse();
        assertThat(service.directWithActiveFranchises("org-x", ONE_ACTIVE)).isTrue();
    }

    @Test
    void openingAFranchiseInADirectOrganizationIsWarnedAboutAndOtherwiseNot() {
        when(uam.operatingModel("org-d")).thenReturn("DIRECT");
        when(uam.operatingModel("org-f")).thenReturn("FRANCHISE");
        FranchiseView opened = franchise(FranchiseConstants.STATUS_ACTIVE);

        assertThat(service.warnIfOpenedInDirectOrganization("org-d", opened)).isTrue();
        assertThat(service.warnIfOpenedInDirectOrganization("org-f", opened)).isFalse();
        assertThat(service.warnIfOpenedInDirectOrganization("org-d", null)).isFalse();
    }

    @Test
    void withNoActiveFranchiseUamIsNotAsked() {
        List<FranchiseView> closedOnly = List.of(franchise(FranchiseConstants.STATUS_CLOSED), franchise(FranchiseConstants.STATUS_SUSPENDED));

        assertThat(service.directWithActiveFranchises("org-a", closedOnly)).isFalse();
        assertThat(service.directWithActiveFranchises("org-a", List.of())).isFalse();
        assertThat(service.directWithActiveFranchises("org-a", null)).isFalse();
        assertThat(service.directWithActiveFranchises(" ", ONE_ACTIVE)).isFalse();
        assertThat(service.directWithActiveFranchises(null, ONE_ACTIVE)).isFalse();
        verify(uam, never()).operatingModel(any());
    }

    @Test
    void theModelIsKeptBrieflyPerOrganizationThenReadAgain() {
        when(uam.operatingModel("org-a")).thenReturn("FRANCHISE", "DIRECT");
        when(uam.operatingModel("org-b")).thenReturn("DIRECT");

        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).isFalse();
        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).as("cached").isFalse();
        assertThat(service.directWithActiveFranchises("org-b", ONE_ACTIVE)).as("another organization has its own answer").isTrue();
        verify(uam, times(1)).operatingModel("org-a");

        clock.advance(Duration.ofSeconds(FranchiseConstants.OPERATING_MODEL_CACHE_SECONDS));
        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).as("expired, read again").isTrue();
        verify(uam, times(2)).operatingModel("org-a");
    }

    @Test
    void aUamOutageLeavesTheFlagOffAndIsNotCached() {
        when(uam.operatingModel("org-a"))
                .thenThrow(new DownstreamUnavailableException("uam", DownstreamUnavailableException.Reason.FAILED, new RuntimeException("down")))
                .thenReturn("DIRECT");

        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).isFalse();
        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).as("asked again after the outage").isTrue();
    }

    @Test
    void aUamRefusalLeavesTheFlagOff() {
        when(uam.operatingModel("org-a")).thenThrow(FranchiseException.notFound("Organization not found"));

        assertThat(service.directWithActiveFranchises("org-a", ONE_ACTIVE)).isFalse();
    }

    /** A clock that tests move forward. */
    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
