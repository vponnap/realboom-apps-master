package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.SaleSplitClient;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitAnswer;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitRequest;
import com.rider.rideservice.config.RideWalletProperties;
import com.rider.rideservice.entity.RideRequestEntity;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Where a ride's platform fee comes from: only the commission plan in force; no plan, no organization or an outage is never a guess. */
class RideFeeSourceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC);

    private SaleSplitClient splits;
    private RideWalletProperties properties;
    private RideFeeSource fees;

    @BeforeEach
    void setUp() {
        splits = mock(SaleSplitClient.class);
        properties = new RideWalletProperties();
        fees = new RideFeeSource(splits, properties, CLOCK);
    }

    private static RideRequestEntity ride(String tenant, String operatorType, String operatorId) {
        return RideRequestEntity.builder().id("r1").tenantId(tenant).cityCode("VJW").operatorType(operatorType).operatorId(operatorId).build();
    }

    private static SplitAnswer answer(String platform, String provider) {
        return new SplitAnswer("p1", 2, "CITY_VERTICAL", new Money("INR", new BigDecimal("100.00")),
                new Money("INR", new BigDecimal(platform)), new Money("INR", new BigDecimal(provider)));
    }

    @Test
    void aCompanyRunRideIsSplitByItsOrganizationsPlan() {
        when(splits.split(any())).thenReturn(Optional.of(answer("15.00", "85.00")));

        RideFareSplit split = fees.splitOf(ride("org-a", "ORGANIZATION", "org-a"), new BigDecimal("100"));

        assertThat(split.fare()).isEqualByComparingTo("100.00");
        assertThat(split.platformFee()).isEqualByComparingTo("15.00");
        assertThat(split.driverShare()).isEqualByComparingTo("85.00");
        ArgumentCaptor<SplitRequest> asked = ArgumentCaptor.forClass(SplitRequest.class);
        verify(splits).split(asked.capture());
        assertThat(asked.getValue()).isEqualTo(new SplitRequest("org-a", null, "BESTRIDE_RIDER_APP", "VJW", Money.of(new BigDecimal("100.00"), "INR"),
                "2026-11-08", "RIDE_COMPLETED", null));
    }

    @Test
    void aFranchiseRideAsksForItsFranchiseAndEverythingButTheDriversShareIsThePlatforms() {
        // 5 to the platform and 10 to the owner: the wallet books 15 as revenue, the franchise ledger pays the owner from it.
        when(splits.split(any())).thenReturn(Optional.of(answer("5.00", "85.00")));

        RideFareSplit split = fees.splitOf(ride("org-a", "FRANCHISE", "f-1"), new BigDecimal("100"));

        assertThat(split.platformFee()).isEqualByComparingTo("15.00");
        assertThat(split.driverShare()).isEqualByComparingTo("85.00");
        ArgumentCaptor<SplitRequest> asked = ArgumentCaptor.forClass(SplitRequest.class);
        verify(splits).split(asked.capture());
        assertThat(asked.getValue().franchiseId()).isEqualTo("f-1");
    }

    @Test
    void aRideWithoutAnOrganizationIsRefusedNeverGivenAFixedFee() {
        for (String tenant : new String[] {null, " "}) {
            assertThatThrownBy(() -> fees.splitOf(ride(tenant, null, null), new BigDecimal("100")))
                    .as("tenant '%s'", tenant)
                    .isInstanceOfSatisfying(RideSplitUnavailableException.class,
                            e -> assertThat(e.reason()).isEqualTo(RideSplitUnavailableException.Reason.NO_ORGANIZATION))
                    .hasMessageContaining("r1");
        }
        verify(splits, never()).split(any());
    }

    @Test
    void noPlanInForceIsNeverAGuess() {
        when(splits.split(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fees.splitOf(ride("org-a", "ORGANIZATION", "org-a"), new BigDecimal("100")))
                .isInstanceOfSatisfying(RideSplitUnavailableException.class,
                        e -> assertThat(e.reason()).isEqualTo(RideSplitUnavailableException.Reason.NO_PLAN))
                .hasMessageContaining("No commission plan");
    }

    @Test
    void anImpossibleShareOrAnOutageStopsTheSettlement() {
        when(splits.split(any())).thenReturn(Optional.of(answer("0", "120.00")));
        assertThatThrownBy(() -> fees.splitOf(ride("org-a", "ORGANIZATION", "org-a"), new BigDecimal("100")))
                .isInstanceOfSatisfying(RideSplitUnavailableException.class,
                        e -> assertThat(e.reason()).isEqualTo(RideSplitUnavailableException.Reason.IMPOSSIBLE_SHARE));
        when(splits.split(any())).thenReturn(Optional.of(answer("0", "-1.00")));
        assertThatThrownBy(() -> fees.splitOf(ride("org-a", "ORGANIZATION", "org-a"), new BigDecimal("100")))
                .isInstanceOf(RideSplitUnavailableException.class);

        when(splits.split(any())).thenThrow(new DownstreamUnavailableException("franchise-service",
                DownstreamUnavailableException.Reason.TIMEOUT, null));
        assertThatThrownBy(() -> fees.splitOf(ride("org-a", "ORGANIZATION", "org-a"), new BigDecimal("100")))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void theSplitNamesTheDriverAndTheRideEventSoTheDriversFranchisePlanApplies() {
        when(splits.split(any())).thenReturn(Optional.of(answer("0.00", "100.00")));
        RideRequestEntity ride = ride("org-a", "FRANCHISE", "pickup-f");
        ride.setDriverId("driver-1");

        RideFareSplit split = fees.splitOf(ride, new BigDecimal("100"));

        assertThat(split.driverShare()).isEqualByComparingTo("100.00");
        ArgumentCaptor<SplitRequest> asked = ArgumentCaptor.forClass(SplitRequest.class);
        verify(splits).split(asked.capture());
        assertThat(asked.getValue().providerUserId()).isEqualTo("driver-1");
        assertThat(asked.getValue().eventType()).isEqualTo("RIDE_COMPLETED");
        assertThat(asked.getValue().franchiseId()).isEqualTo("pickup-f");
    }

    @Test
    void thePlanIsTheOneInForceOnTheRidesOwnDayNotTheDayTheSplitIsFixed() {
        when(splits.split(any())).thenReturn(Optional.of(answer("15.00", "85.00")));
        RideRequestEntity ride = ride("org-a", "ORGANIZATION", "org-a");
        ride.setCreatedAt(java.time.LocalDateTime.of(2026, 11, 2, 23, 30));

        fees.splitOf(ride, new BigDecimal("100"));

        ArgumentCaptor<SplitRequest> asked = ArgumentCaptor.forClass(SplitRequest.class);
        verify(splits).split(asked.capture());
        assertThat(asked.getValue().occurredOn()).isEqualTo("2026-11-02");
    }
}
