package com.rider.pricingservice.service;


import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.VehicleRateEmbeddable;
import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.repository.FareConfigRepository;
import com.rider.pricingservice.config.PricingSettings;
import com.rider.pricingservice.security.FareQuoteProperties;
import com.rider.pricingservice.security.FareQuoteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Unit test for the ported fare formula: baseFare + distanceKm*perKmRate +
 * durationMinutes*perMinuteRate + waitingMinutes*waitingChargePerMin, floored at
 * minimumFare, times surgeMultiplier. nightChargePct is pinned to 0 in the fixture so
 * this test is deterministic regardless of the wall-clock time it runs at.
 */
@ExtendWith(MockitoExtension.class)
class FareCalculationServiceTest {

    @Mock
    private FareConfigRepository fareConfigRepository;

    private FareCalculationService fareCalculationService;

    @BeforeEach
    void setUp() {
        SurgeService surgeService = new SurgeService();
        FareQuoteService fareQuoteService = new FareQuoteService(new FareQuoteProperties(), new PricingSettings(new FareQuoteProperties()));
        PricingSettings settings = new PricingSettings(new FareQuoteProperties());
        fareCalculationService = new FareCalculationService(fareConfigRepository, surgeService, fareQuoteService,
                new FareConfigCache(new FareConfigCacheProperties(), java.time.Clock.systemUTC()),
                new CityResolver((com.railcab.configclient.city.CityLocator) null),
                org.mockito.Mockito.mock(GeoZoneCatalog.class), settings, new LongPickupFeeService(settings, new MoneyProperties()),
                java.time.Clock.systemUTC(), new MoneyProperties());
    }

    private FareConfigEntity bikeConfig(double baseFare, double perKmRate, double perMinuteRate,
                                         double minimumFare, double waitingChargePerMin) {
        VehicleRateEmbeddable rate = new VehicleRateEmbeddable();
        rate.setBaseFare(java.math.BigDecimal.valueOf(baseFare));
        rate.setPerKmRate(java.math.BigDecimal.valueOf(perKmRate));
        rate.setPerMinuteRate(java.math.BigDecimal.valueOf(perMinuteRate));
        rate.setMinimumFare(java.math.BigDecimal.valueOf(minimumFare));
        rate.setNightChargePct(0);
        rate.setWaitingChargePerMin(java.math.BigDecimal.valueOf(waitingChargePerMin));

        Map<String, VehicleRateEmbeddable> rates = new LinkedHashMap<>();
        rates.put("BIKE", rate);

        FareConfigEntity config = new FareConfigEntity();
        config.setId("cfg-1");
        config.setActive(true);
        config.setVehicleRates(rates);
        return config;
    }

    @Test
    void computesBaseDistanceAndTimeCharges() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0)));

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("BIKE");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(15.0);

        FareEstimateResponse response = fareCalculationService.estimate(request);

        assertThat(response.getBaseFare().value()).isEqualByComparingTo("15.0");
        assertThat(response.getDistanceCharge().value()).isEqualByComparingTo("80.0"); // 10km * 8/km
        assertThat(response.getTimeCharge().value()).isEqualByComparingTo("15.0");     // 15min * 1/min
        assertThat(response.getSubtotal().value()).isEqualByComparingTo("110.0");
        assertThat(response.getSurgeMultiplier()).isEqualTo(1.0);
        assertThat(response.getTotal().value()).isEqualByComparingTo("110.0");
        assertThat(response.getQuoteToken()).isNull(); // no pickup coordinates supplied
    }

    @Test
    void pricesAVehicleTypeOnboardedInConfigFromItsRateCardLine() {
        FareConfigEntity config = bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0);
        VehicleRateEmbeddable suv = new VehicleRateEmbeddable();
        suv.setBaseFare(java.math.BigDecimal.valueOf(100));
        suv.setPerKmRate(java.math.BigDecimal.valueOf(10));
        suv.setPerMinuteRate(java.math.BigDecimal.valueOf(2));
        suv.setMinimumFare(java.math.BigDecimal.valueOf(120));
        suv.setNightChargePct(0);
        suv.setWaitingChargePerMin(java.math.BigDecimal.ZERO);
        config.getVehicleRates().put("SUV_XL", suv);
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.of(config));

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("suv xl");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(5.0);

        // 100 + 10km*10 + 5min*2 = 210
        assertThat(fareCalculationService.estimate(request).getTotal().value()).isEqualByComparingTo("210.0");
    }

    @Test
    void anOnboardedTypeWithNoRateCardLineIsRefusedRatherThanPricedAtAnotherTypesRate() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0)));

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("SUV_XL");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(5.0);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> fareCalculationService.estimate(request))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Unknown vehicle type");
    }

    @Test
    void floorsAtMinimumFareForShortTrips() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0)));

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("BIKE");
        request.setDistanceKm(0.1);
        request.setDurationMinutes(0.0);

        FareEstimateResponse response = fareCalculationService.estimate(request);

        // 15 + 0.1*8 = 15.8, below the 20.0 minimum fare -> floored at 20.0
        assertThat(response.getTotal().value()).isEqualByComparingTo("20.0");
    }

    @Test
    void addsWaitingChargeOnTopOfSubtotal() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 2.0)));

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("BIKE");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(15.0);
        request.setWaitingMinutes(5.0);

        FareEstimateResponse response = fareCalculationService.estimate(request);

        assertThat(response.getWaitingChargeAmount().value()).isEqualByComparingTo("10.0"); // 5min * 2/min
        assertThat(response.getTotal().value()).isEqualByComparingTo("120.0"); // 110 subtotal + 10 waiting
    }

    @Test
    void issuesQuoteTokenOnlyWhenPickupCoordinatesSupplied() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0)));

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("BIKE");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(15.0);
        request.setPickupLat(12.9716);
        request.setPickupLng(77.5946);

        FareEstimateResponse response = fareCalculationService.estimate(request);

        assertThat(response.getQuoteToken()).isNotNull();
    }

    @Test
    void fallsBackToDefaultRatesWhenNoActiveConfig() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.empty());

        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("AUTO");
        request.setDistanceKm(5.0);
        request.setDurationMinutes(10.0);

        FareEstimateResponse response = fareCalculationService.estimate(request);

        // Should not throw and should return a positive total using the built-in fallback rates.
        assertThat(response.getTotal().value()).isGreaterThan(java.math.BigDecimal.ZERO);
    }

    @Test
    void repeatedEstimatesReadTheConfigOnceAndGiveTheSameFare() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0)));
        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("BIKE");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(15.0);

        FareEstimateResponse first = fareCalculationService.estimate(request);
        FareEstimateResponse second = fareCalculationService.estimate(request);

        assertThat(second.getTotal().value()).isEqualByComparingTo(first.getTotal().value());
        org.mockito.Mockito.verify(fareConfigRepository, org.mockito.Mockito.times(1))
                .findActiveFor(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void configReadFailureUsesFallbackRatesAndIsRetriedNextTime() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new IllegalStateException("db down"))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 1.0)));
        FareEstimateRequest request = new FareEstimateRequest();
        request.setVehicleType("BIKE");
        request.setDistanceKm(10.0);
        request.setDurationMinutes(15.0);

        assertThat(fareCalculationService.loadActiveConfig()).isNull();
        assertThat(fareCalculationService.loadActiveConfig()).isNotNull();
    }

    @Test
    void waitingRateComesFromTheRateCardLineOfTheVehicleType() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, 2.5)));

        com.rider.pricingservice.dto.WaitingRateResponse rate = fareCalculationService.waitingRate(null, "bike");

        assertThat(rate.waitingChargePerMin()).isEqualByComparingTo("2.5");
        assertThat(rate.waitingChargePerMin().scale()).isEqualTo(4);
        assertThat(rate.vehicleType()).isEqualTo("BIKE");
    }

    @Test
    void waitingRateFallsBackToTheBuiltInRatesWhenNoCardIsActive() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());

        com.rider.pricingservice.dto.WaitingRateResponse rate = fareCalculationService.waitingRate(null, "Cab Economy");

        assertThat(rate.waitingChargePerMin()).isEqualByComparingTo("1.5");
        assertThat(rate.cityCode()).isNull();
        assertThat(rate.vehicleType()).isEqualTo("CAB_ECONOMY");
    }

    @Test
    void waitingRateNeverReturnsANegativeRate() {
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.of(bikeConfig(15.0, 8.0, 1.0, 20.0, -3.0)));

        assertThat(fareCalculationService.waitingRate(null, "BIKE").waitingChargePerMin()).isEqualByComparingTo("0");
    }

    @Test
    void waitingRateRefusesAMissingOrUnknownVehicleTypeLikeTheEstimate() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> fareCalculationService.waitingRate(null, " "))
                .isInstanceOf(IllegalArgumentException.class);
        when(fareConfigRepository.findActiveFor(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> fareCalculationService.waitingRate(null, "SUV_XL"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Unknown vehicle type");
    }
}
