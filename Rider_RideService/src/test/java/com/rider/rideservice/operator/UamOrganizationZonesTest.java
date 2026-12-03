package com.rider.rideservice.operator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.OperatorLookupClient;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The organization's time zone from UAM: cached, a bad name ignored, and an outage never breaks the caller. */
class UamOrganizationZonesTest {

    private final OperatorLookupClient lookups = mock(OperatorLookupClient.class);
    private final RideOperatorProperties properties = new RideOperatorProperties();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-09T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void theZoneUamNamesIsReturnedAndCached() {
        when(lookups.organizationTimeZone("org-a")).thenReturn(Optional.of("America/New_York"));
        UamOrganizationZones zones = new UamOrganizationZones(lookups, properties, clock);

        assertThat(zones.zoneOf("org-a")).contains(ZoneId.of("America/New_York"));
        assertThat(zones.zoneOf("org-a")).contains(ZoneId.of("America/New_York"));
        verify(lookups, times(1)).organizationTimeZone("org-a");
    }

    @Test
    void anUnknownZoneNameOrNoOrganizationGivesNone() {
        when(lookups.organizationTimeZone("org-a")).thenReturn(Optional.of("Mars/Olympus"));
        UamOrganizationZones zones = new UamOrganizationZones(lookups, properties, clock);

        assertThat(zones.zoneOf("org-a")).isEmpty();
        assertThat(zones.zoneOf(" ")).isEmpty();
        assertThat(new UamOrganizationZones((OperatorLookupClient) null, properties, clock).zoneOf("org-a")).isEmpty();
    }

    @Test
    void aUamOutageAnswersNoneInsteadOfFailingTheSale() {
        when(lookups.organizationTimeZone("org-a")).thenThrow(
                new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThat(new UamOrganizationZones(lookups, properties, clock).zoneOf("org-a")).isEmpty();
    }
}
