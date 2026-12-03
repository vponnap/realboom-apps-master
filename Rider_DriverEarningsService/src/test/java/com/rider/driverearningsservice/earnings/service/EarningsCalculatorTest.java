package com.rider.driverearningsservice.earnings.service;


import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.client.RideServiceClient;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EarningsCalculatorTest {

    private final RideServiceClient rideServiceClient = mock(RideServiceClient.class);
    private final DriverPayoutRepository payoutRepository = mock(DriverPayoutRepository.class);
    private final DriverEarningsProperties properties = new DriverEarningsProperties();
    private final EarningsCalculator calculator =
            new EarningsCalculator(rideServiceClient, payoutRepository, properties);

    @Test
    void completedRidesFiltersOutNonCompletedStatuses() {
        when(rideServiceClient.getDriverRideHistory("driver-1", "Bearer t")).thenReturn(List.of(
                ride("r1", "RIDE_COMPLETED", "100.00"),
                ride("r2", "CANCELLED", "50.00"),
                ride("r3", "RIDE_STARTED", "80.00")
        ));

        List<RideSummary> completed = calculator.completedRides("driver-1", "Bearer t");

        assertThat(completed).extracting(RideSummary::id).containsExactly("r1");
    }

    @Test
    void roundIsHalfUp() {
        assertThat(calculator.round(new BigDecimal("33.335"))).isEqualByComparingTo("33.34");
        assertThat(calculator.round(new BigDecimal("33.334"))).isEqualByComparingTo("33.33");
    }

    @Test
    void grossSumAddsChargedAmountsExactly() {
        List<RideSummary> rides = List.of(
                ride("r1", "RIDE_COMPLETED", "0.10"),
                ride("r2", "RIDE_COMPLETED", "0.20"),
                ride("r3", "RIDE_COMPLETED", "33.335"));

        // 0.10 + 0.20 + 33.335 = 33.635 exactly (no binary drift) -> 33.64
        assertThat(calculator.grossSum(rides)).isEqualByComparingTo("33.64");
    }

    @Test
    void grossSumFallsBackToEstimatedFareAndZero() {
        RideSummary noFinal = new RideSummary("r1", "RIDE_COMPLETED", "driver-1", Money.of(new BigDecimal("40.00"), "INR"), null, null, null);
        RideSummary noFares = new RideSummary("r2", "RIDE_COMPLETED", "driver-1", null, null, null, null);

        assertThat(calculator.grossSum(List.of(noFinal, noFares))).isEqualByComparingTo("40.00");
        assertThat(calculator.grossSum(List.of())).isEqualByComparingTo("0.00");
    }

    @Test
    void platformFeeIsFareMinusTheFixedShareOfSplitRidesOnly() {
        assertThat(calculator.platformFeeSum(List.of(split("r1", "200.00", "170.00"), split("r2", "100.00", null))))
                .isEqualByComparingTo("30.00");
        assertThat(calculator.platformFeeSum(List.of(split("r2", "100.00", null)))).isEqualByComparingTo("0.00");
    }

    @Test
    void availableForPayoutSubtractsCompletedPayoutsFromAllTimeNet() {
        when(rideServiceClient.getDriverRideHistory("driver-1", "Bearer t")).thenReturn(List.of(
                split("r1", "1000.00", "900.00"), split("r2", "500.00", null)
        ));
        when(payoutRepository.sumCompletedAmountByDriverId("driver-1")).thenReturn(new BigDecimal("300.00"));

        BigDecimal available = calculator.availableForPayout("driver-1", "Bearer t");

        // net = r1's fixed share 900 (r2 is pending split: nothing yet), minus 300 already paid out = 600
        assertThat(available).isEqualByComparingTo("600.00");
    }

    @Test
    void availableForPayoutNeverGoesNegative() {
        when(rideServiceClient.getDriverRideHistory("driver-1", "Bearer t")).thenReturn(List.of(
                ride("r1", "RIDE_COMPLETED", "100.00")
        ));
        when(payoutRepository.sumCompletedAmountByDriverId("driver-1")).thenReturn(new BigDecimal("5000.00"));

        assertThat(calculator.availableForPayout("driver-1", "Bearer t")).isEqualByComparingTo("0.00");
    }

    @Test
    void isOnOrAfterHandlesUnparseableCreatedAtGracefully() {
        RideSummary bad = new RideSummary("r1", "RIDE_COMPLETED", "driver-1", null, Money.of(new BigDecimal("10.00"), "INR"), "not-a-date", null);
        assertThat(calculator.isOnOrAfter(bad, LocalDateTime.now().minusDays(1))).isFalse();
    }

    private RideSummary ride(String id, String status, String fare) {
        return new RideSummary(id, status, "driver-1", Money.of(new BigDecimal(fare), "INR"), Money.of(new BigDecimal(fare), "INR"),
                LocalDateTime.now().toString(), null);
    }

    private static RideSummary split(String id, String fare, String driverShare) {
        return new RideSummary(id, "CLOSED", "driver-1", null, Money.of(new BigDecimal(fare), "INR"), LocalDateTime.now().toString(),
                driverShare == null ? null : Money.of(new BigDecimal(driverShare), "INR"));
    }

    @Test
    void netSumCountsOnlyFixedSharesARideWithoutASplitIsPendingNotEstimated() {
        // r1: plan gave the driver 70; r2 has no fixed share yet: it adds nothing (no percentage is ever applied)
        assertThat(calculator.netSum(List.of(split("r1", "100.00", "70.00"), split("r2", "200.00", null))))
                .isEqualByComparingTo("70.00");
        assertThat(calculator.netSum(List.of(split("r2", "200.00", null)))).isEqualByComparingTo("0.00");
        assertThat(calculator.netSum(List.of())).isEqualByComparingTo("0.00");
    }

    @Test
    void pendingSplitListsTheRidesWithoutAFixedShare() {
        RideSummary fixed = split("r1", "100.00", "70.00");
        RideSummary pending = split("r2", "200.00", null);

        assertThat(calculator.pendingSplit(List.of(fixed, pending))).containsExactly(pending);
        assertThat(calculator.grossSum(calculator.pendingSplit(List.of(fixed, pending)))).isEqualByComparingTo("200.00");
    }

    @Test
    void availableForPayoutUsesTheFixedShares() {
        when(payoutRepository.sumCompletedAmountByDriverId("driver-1")).thenReturn(new BigDecimal("20.00"));
        assertThat(calculator.availableForPayoutFrom("driver-1", List.of(split("r1", "100.00", "70.00"))))
                .isEqualByComparingTo("50.00");
    }

    @Test
    void withWalletPayoutsWhatIsAvailableIsTheWalletsPayableAndRideHistoryIsNotRead() {
        var wallet = mock(com.rider.driverearningsservice.client.WalletEarningsClient.class);
        properties.setWalletPayoutsEnabled(true);
        EarningsCalculator fromWallet = new EarningsCalculator(rideServiceClient, payoutRepository, properties, wallet);
        when(wallet.payable("driver-1")).thenReturn(new BigDecimal("173.00"));

        assertThat(fromWallet.availableForPayout("driver-1", "Bearer t")).isEqualByComparingTo("173.00");
        assertThat(fromWallet.availableForPayoutFrom("driver-1", List.of(split("r1", "100.00", "70.00")))).isEqualByComparingTo("173.00");
        org.mockito.Mockito.verifyNoInteractions(rideServiceClient, payoutRepository);
        assertThat(calculator.walletPayouts()).as("the switch alone, without a wallet client, is not enough").isFalse();
    }
}
