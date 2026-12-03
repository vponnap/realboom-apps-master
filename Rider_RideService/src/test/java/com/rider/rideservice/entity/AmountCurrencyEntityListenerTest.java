package com.rider.rideservice.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rider.rideservice.shared.DefaultCurrency;
import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** Every ride and trip-history row written through JPA carries a currency next to each amount that is set (V20 checks). */
class AmountCurrencyEntityListenerTest {

    @SuppressWarnings("unchecked")
    private static AmountCurrencyEntityListener listener(String configured) {
        ObjectProvider<DefaultCurrency> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(configured == null ? null : () -> configured);
        return new AmountCurrencyEntityListener(provider);
    }

    @Test
    void aNewRideTakesTheConfiguredCurrencyForEveryAmountItHas() {
        RideRequestEntity ride = RideRequestEntity.builder().estimatedFare(new BigDecimal("120.00"))
                .longPickupFee(new BigDecimal("10.00")).waitingChargePerMin(new BigDecimal("1.5000")).build();

        listener("AED").recordCurrencies(ride);

        assertThat(ride.getEstimatedFareCurrency()).isEqualTo("AED");
        assertThat(ride.getLongPickupFeeCurrency()).isEqualTo("AED");
        assertThat(ride.getWaitingChargePerMinCurrency()).isEqualTo("AED");
        assertThat(ride.getFinalFareCurrency()).isNull();
        assertThat(ride.getDiscountAmountCurrency()).isNull();
        assertThat(ride.getCancellationFeeCurrency()).isNull();
        assertThat(ride.getPlatformFeeCurrency()).isNull();
        assertThat(ride.getDriverShareCurrency()).isNull();
        assertThat(ride.getWaitingChargeCurrency()).isNull();
    }

    @Test
    void aLaterAmountTakesTheCurrencyTheRideIsAlreadyRecordedIn() {
        RideRequestEntity ride = RideRequestEntity.builder().estimatedFare(new BigDecimal("120.00"))
                .estimatedFareCurrency("USD").build();
        ride.setFinalFare(new BigDecimal("130.00"));
        ride.setCancellationFee(new BigDecimal("50.00"));
        ride.setDiscountAmount(new BigDecimal("5.00"));
        ride.setPlatformFee(new BigDecimal("13.00"));
        ride.setDriverShare(new BigDecimal("117.00"));
        ride.setWaitingCharge(new BigDecimal("3.00"));

        listener("INR").recordCurrencies(ride);

        assertThat(ride.getFinalFareCurrency()).isEqualTo("USD");
        assertThat(ride.getCancellationFeeCurrency()).isEqualTo("USD");
        assertThat(ride.getDiscountAmountCurrency()).isEqualTo("USD");
        assertThat(ride.getPlatformFeeCurrency()).isEqualTo("USD");
        assertThat(ride.getDriverShareCurrency()).isEqualTo("USD");
        assertThat(ride.getWaitingChargeCurrency()).isEqualTo("USD");
        assertThat(ride.currency("INR")).isEqualTo("USD");
    }

    @Test
    void aClearedAmountLosesItsCurrency() {
        RideRequestEntity ride = RideRequestEntity.builder().estimatedFare(new BigDecimal("120.00"))
                .estimatedFareCurrency("INR").longPickupFeeCurrency("INR").build();

        listener("INR").recordCurrencies(ride);

        assertThat(ride.getLongPickupFeeCurrency()).isNull();
        assertThat(ride.getEstimatedFareCurrency()).isEqualTo("INR");
    }

    @Test
    void tripHistoryKeepsItsCurrencyAndWithoutAConfiguredOneTheDefaultIsUsed() {
        TripHistoryEntity fresh = TripHistoryEntity.builder().finalFare(BigDecimal.TEN).build();
        TripHistoryEntity stored = TripHistoryEntity.builder().finalFare(BigDecimal.TEN).finalFareCurrency("USD").build();
        TripHistoryEntity noFare = TripHistoryEntity.builder().finalFareCurrency("USD").build();

        listener(null).recordCurrencies(fresh);
        listener(null).recordCurrencies(stored);
        listener(null).recordCurrencies(noFare);
        listener(null).recordCurrencies("not an entity");

        assertThat(fresh.getFinalFareCurrency()).isEqualTo(Money.DEFAULT_CURRENCY);
        assertThat(stored.getFinalFareCurrency()).isEqualTo("USD");
        assertThat(noFare.getFinalFareCurrency()).isNull();
    }

    @Test
    void aRideWithNoAmountHasTheDefaultAsItsCurrency() {
        assertThat(new RideRequestEntity().currency("INR")).isEqualTo("INR");
        assertThat(Money.currencyOf(null, "INR")).isNull();
        assertThat(Money.firstSet(null, "INR")).isEqualTo("INR");
    }

    @Test
    void anAmountLeavesTheServiceInTheRidesCurrency() {
        RideRequestEntity usd = RideRequestEntity.builder().estimatedFare(new BigDecimal("10")).estimatedFareCurrency("USD").build();

        assertThat(usd.money(new BigDecimal("12.5"))).isEqualTo(new Money("USD", new BigDecimal("12.50")));
        assertThat(usd.money(null)).isNull();
        assertThat(new RideRequestEntity().money(BigDecimal.ONE)).isEqualTo(new Money(Money.DEFAULT_CURRENCY, new BigDecimal("1.00")));
    }
}
