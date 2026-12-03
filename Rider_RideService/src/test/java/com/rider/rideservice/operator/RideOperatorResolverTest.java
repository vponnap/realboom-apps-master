package com.rider.rideservice.operator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.OperatorLookupClient;
import com.rider.rideservice.client.dto.OperatorLookups.OperatorAnswer;
import com.rider.rideservice.serviceability.RideNotServiceableException;
import com.rider.rideservice.serviceability.ServiceabilityConstants;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A ride's operator at booking: the organization for DIRECT, the covering franchise for FRANCHISE (refused when none covers), and for HYBRID the covering franchise or else the organization. */
class RideOperatorResolverTest {

    private static final String APP = "BESTRIDE_RIDER_APP";
    private static final CityLookup LINKED = CityLookup.found(area("VJW", "loc-vjw"));
    private static final CityLookup UNLINKED = CityLookup.found(area("GNT", null));

    private OperatorLookupClient lookups;
    private RideOperatorProperties properties;
    private MutableClock clock;
    private RideOperatorResolver resolver;

    private static ServiceArea area(String code, String locationId) {
        return new ServiceArea(code, code, "TIER_2", "Asia/Kolkata", "LIVE", new GeoPoint(16.5, 80.6), 10.0, List.of(), null, locationId);
    }

    private static DownstreamUnavailableException down(String name) {
        return new DownstreamUnavailableException(name, DownstreamUnavailableException.Reason.TIMEOUT, null);
    }

    @BeforeEach
    void setUp() {
        lookups = mock(OperatorLookupClient.class);
        properties = new RideOperatorProperties();
        properties.setEnabled(true);
        clock = new MutableClock(Instant.parse("2026-11-08T10:00:00Z"));
        resolver = new RideOperatorResolver(lookups, properties, clock);
    }

    @Test
    void aDirectOrganizationOperatesItsRidesItselfWithoutAskingTheFranchiseService() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("DIRECT"));

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
        assertThat(resolver.resolve("org-a", CityLookup.outside())).isEqualTo(SaleOperator.organization("org-a"));
        assertThat(resolver.resolve("org-a", CityLookup.unknown())).isEqualTo(SaleOperator.organization("org-a"));
        verify(lookups, never()).coveringFranchise(anyString(), anyString(), anyString());
    }

    @Test
    void anOrganizationWithNoAnsweredModelIsDirect() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.empty());

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
    }

    @Test
    void aFranchiseOrganizationsRideGoesToTheFranchiseCoveringThePickupCity() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw")).thenReturn(Optional.of(new OperatorAnswer(true, "f-1", "RBM-00001", "loc-krishna")));

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.franchise("f-1"));
    }

    @Test
    void aFranchiseOrganizationRefusesARideNoFranchiseCovers() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("franchise"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw")).thenReturn(Optional.empty());

        assertNotServed(() -> resolver.resolve("org-a", LINKED));
        assertNotServed(() -> resolver.resolve("org-a", CityLookup.outside()));
        assertNotServed(() -> resolver.resolve("org-a", UNLINKED));
        verify(lookups, times(1)).coveringFranchise(anyString(), anyString(), anyString());
    }

    @Test
    void theRefusalCarriesThePlaceSoTheCustomerCanAskForServiceThere() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.resolve("org-a", LINKED))
                .extracting(e -> ((RideNotServiceableException) e).getDetails())
                .isEqualTo(new AreaNotServed("loc-vjw", APP, "VJW"));
        assertThatThrownBy(() -> resolver.resolve("org-a", UNLINKED))
                .extracting(e -> ((RideNotServiceableException) e).getDetails())
                .isEqualTo(new AreaNotServed(null, APP, "GNT"));
    }

    @Test
    void aFranchiseBookingWhosePickupCityIsUnknownIsUnavailableNotBookedWithoutAnOperator() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("FRANCHISE"));

        assertThatThrownBy(() -> resolver.resolve("org-a", CityLookup.unknown())).isInstanceOf(DownstreamUnavailableException.class);
        assertThatThrownBy(() -> resolver.resolve("org-a", null)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aFranchiseServiceOutageReachesTheCaller() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.coveringFranchise(any(), any(), any())).thenThrow(down("franchise-service"));

        assertThatThrownBy(() -> resolver.resolve("org-a", LINKED)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aHybridOrganizationsRideInACoveredPlaceGoesToItsFranchise() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("HYBRID"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw")).thenReturn(Optional.of(new OperatorAnswer(true, "f-1", "RBM-00001", "loc-krishna")));

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.franchise("f-1"));
    }

    @Test
    void aHybridOrganizationOperatesAnUncoveredPlaceItselfInsteadOfRefusing() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("hybrid"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw")).thenReturn(Optional.empty());

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
        // A city not linked to a place, or outside the service areas, cannot be covered by a franchise: the organization runs it.
        assertThat(resolver.resolve("org-a", UNLINKED)).isEqualTo(SaleOperator.organization("org-a"));
        assertThat(resolver.resolve("org-a", CityLookup.outside())).isEqualTo(SaleOperator.organization("org-a"));
        verify(lookups, times(1)).coveringFranchise(anyString(), anyString(), anyString());
    }

    @Test
    void aHybridBookingIsRefusedNotGivenToTheOrganizationWhenCoverageCannotBeKnown() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("HYBRID"));
        when(lookups.coveringFranchise(any(), any(), any())).thenThrow(down("franchise-service"));

        // Franchise service down: the place may be franchised, so booking it as ORGANIZATION could take a franchise's sale.
        assertThatThrownBy(() -> resolver.resolve("org-a", LINKED)).isInstanceOf(DownstreamUnavailableException.class);
        // Config down: the place is not known at all.
        assertThatThrownBy(() -> resolver.resolve("org-a", CityLookup.unknown())).isInstanceOf(DownstreamUnavailableException.class);
        assertThatThrownBy(() -> resolver.resolve("org-a", null)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aHybridBookingDuringALongUamOutageIsRefused() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("HYBRID"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw")).thenReturn(Optional.empty());
        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
        when(lookups.operatingModel("org-a")).thenThrow(down("uam-service"));

        clock.advance(Duration.ofMinutes(10));
        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
        clock.advance(Duration.ofMinutes(6));
        assertThatThrownBy(() -> resolver.resolve("org-a", LINKED)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aModelThisVersionDoesNotKnowIsTreatedAsDirect() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("PARTNER"));

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
        assertThat(resolver.resolve("org-a", CityLookup.unknown())).isEqualTo(SaleOperator.organization("org-a"));
        verify(lookups, never()).coveringFranchise(anyString(), anyString(), anyString());
    }

    @Test
    void theChoiceIsOffUnlessAnEnvironmentSwitchesItOn() {
        RideOperatorResolver byDefault = new RideOperatorResolver(lookups, new RideOperatorProperties(), clock);

        assertThat(byDefault.resolve("org-a", LINKED)).isNull();
        verify(lookups, never()).operatingModel(any());
    }

    @Test
    void switchedOffOrWithoutAnOrganizationNoOperatorIsDecided() {
        assertThat(resolver.resolve(null, LINKED)).isNull();
        assertThat(resolver.resolve(" ", LINKED)).isNull();
        properties.setEnabled(false);
        assertThat(resolver.resolve("org-a", LINKED)).isNull();
        verify(lookups, never()).operatingModel(any());
    }

    @Test
    void theModelIsReusedWhileFreshAndAskedAgainAfterwards() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("DIRECT"));

        resolver.resolve("org-a", LINKED);
        clock.advance(Duration.ofSeconds(59));
        resolver.resolve("org-a", LINKED);
        verify(lookups, times(1)).operatingModel("org-a");

        clock.advance(Duration.ofSeconds(2));
        resolver.resolve("org-a", LINKED);
        verify(lookups, times(2)).operatingModel("org-a");
    }

    @Test
    void aShortUamOutageUsesTheCachedModelButALongOneReachesTheCaller() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("DIRECT"));
        resolver.resolve("org-a", LINKED);
        when(lookups.operatingModel("org-a")).thenThrow(down("uam-service"));

        clock.advance(Duration.ofMinutes(10));
        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));

        clock.advance(Duration.ofMinutes(6));
        assertThatThrownBy(() -> resolver.resolve("org-a", LINKED)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aUamOutageWithNothingCachedReachesTheCaller() {
        when(lookups.operatingModel("org-a")).thenThrow(down("uam-service"));

        assertThatThrownBy(() -> resolver.resolve("org-a", LINKED)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void eachOrganizationHasItsOwnModelAndTheCacheStaysBounded() {
        properties.setMaxCachedOrganizations(1);
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("DIRECT"));
        when(lookups.operatingModel("org-b")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.coveringFranchise("org-b", APP, "loc-vjw")).thenReturn(Optional.of(new OperatorAnswer(true, "f-9", "RBM-00009", "loc-vjw")));

        assertThat(resolver.resolve("org-a", LINKED)).isEqualTo(SaleOperator.organization("org-a"));
        assertThat(resolver.resolve("org-b", LINKED)).isEqualTo(SaleOperator.franchise("f-9"));
        // org-a was dropped to keep the cache at its bound, so it is asked again.
        resolver.resolve("org-a", LINKED);
        verify(lookups, times(2)).operatingModel("org-a");
    }

    @Test
    void anOperatorAlwaysHasATypeAndAnId() {
        assertThatThrownBy(() -> new SaleOperator(null, "x")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SaleOperator.franchise(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void thePickupPointIsSentWithTheCitySoAWardFranchiseInsideTheCityIsFound() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.coveringFranchise("org-a", APP, "loc-vjw", 16.51, 80.62))
                .thenReturn(Optional.of(new OperatorAnswer(true, "f-ward", "RBM-00007", "loc-ward-12")));

        assertThat(resolver.resolve("org-a", LINKED, 16.51, 80.62)).isEqualTo(SaleOperator.franchise("f-ward"));
        verify(lookups, never()).coveringFranchise(anyString(), anyString(), anyString());
    }

    @Test
    void aCityNotLinkedToAPlaceIsMatchedFromThePickupPointInsteadOfBeingRefused() {
        when(lookups.operatingModel("org-a")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.coveringFranchise("org-a", APP, null, 16.3, 80.4))
                .thenReturn(Optional.of(new OperatorAnswer(true, "f-gnt", "RBM-00008", "loc-gnt")));

        assertThat(resolver.resolve("org-a", UNLINKED, 16.3, 80.4)).isEqualTo(SaleOperator.franchise("f-gnt"));
    }

    @Test
    void aPointNoFranchiseCoversIsStillRefusedForFranchiseAndBookedByTheOrganizationForHybrid() {
        when(lookups.operatingModel("org-f")).thenReturn(Optional.of("FRANCHISE"));
        when(lookups.operatingModel("org-h")).thenReturn(Optional.of("HYBRID"));
        when(lookups.coveringFranchise(anyString(), anyString(), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble())).thenReturn(Optional.empty());

        assertNotServed(() -> resolver.resolve("org-f", UNLINKED, 16.3, 80.4));
        assertThat(resolver.resolve("org-h", UNLINKED, 16.3, 80.4)).isEqualTo(SaleOperator.organization("org-h"));
        // A point outside every city is not asked about: the city decides serviceability first.
        assertNotServed(() -> resolver.resolve("org-f", CityLookup.outside(), 16.3, 80.4));
    }

    private static void assertNotServed(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(RideNotServiceableException.class)
                .hasMessage(ServiceabilityConstants.MESSAGE_AREA_NOT_SERVED)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_AREA_NOT_SERVED);
    }

    /** A clock the test moves forward. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration by) {
            now = now.plus(by);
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
