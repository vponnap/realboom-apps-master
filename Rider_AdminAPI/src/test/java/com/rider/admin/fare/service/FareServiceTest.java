package com.rider.admin.fare.service;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.fare.repository.FareRepository;
import com.rider.admin.shared.enums.VehicleType;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Fare configuration normalisation and fare calculation. */
class FareServiceTest {

    private FareRepository repo;
    private FareService service;

    @BeforeEach
    void setUp() {
        repo = mock(FareRepository.class);
        service = new FareService(repo);
    }

    private static FareConfig.VehicleRate rate(double base, double km, double min, double minimum) {
        FareConfig.VehicleRate r = new FareConfig.VehicleRate();
        r.setBaseFareValue(BigDecimal.valueOf(base));
        r.setPerKmRateValue(BigDecimal.valueOf(km));
        r.setPerMinuteRateValue(BigDecimal.valueOf(min));
        r.setMinimumFareValue(BigDecimal.valueOf(minimum));
        return r;
    }

    private FareConfig activeWith(Map<String, FareConfig.VehicleRate> rates) {
        FareConfig c = new FareConfig();
        c.setVehicleRates(rates);
        when(repo.findActiveConfig()).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void activeConfigNormalisesKeysAndFillsEveryVehicleType() {
        activeWith(new HashMap<>(Map.of("cab-economy", rate(50, 10, 1, 80))));

        FareConfig config = service.getActiveConfig();

        assertThat(config.getVehicleRates()).containsKeys(java.util.Arrays.stream(VehicleType.values()).map(Enum::name).toArray(String[]::new));
        assertThat(config.getVehicleRates().get("CAB_ECONOMY").baseFareValue()).isEqualByComparingTo("50");
        assertThat(config.getVehicleRates().get("BIKE").baseFareValue()).isZero();
    }

    @Test
    void activeConfigWithoutRatesUsesTheLegacyRates() {
        activeWith(null);
        when(repo.legacyVehicleRates()).thenReturn(Map.of("auto", rate(30, 8, 0.5, 40)));

        assertThat(service.getActiveConfig().getVehicleRates().get("AUTO").baseFareValue()).isEqualByComparingTo("30");
    }

    @Test
    void missingActiveConfigIsNotFound() {
        when(repo.findActiveConfig()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getActiveConfig()).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void updateConfigStampsTheCallerAndActivates() {
        when(repo.activate(any(FareConfig.class))).thenAnswer(i -> i.getArgument(0));
        FareConfig c = new FareConfig();

        FareConfig saved = service.updateConfig(c, new AuthContext("admin-1", "ADMIN"));

        assertThat(saved.getCreatedBy()).isEqualTo("admin-1");
        assertThat(saved.getEffectiveFrom()).isNotNull();
        assertThat(saved.getVehicleRates()).hasSize(VehicleType.values().length);
    }

    @Test
    void calculateFareAppliesDistanceTimeSurgeAndMinimum() {
        activeWith(new HashMap<>(Map.of("AUTO", rate(20, 10, 2, 100))));

        Map<String, Object> normal = service.calculateFare("auto", 5, 10, 1.0);
        assertThat(normal).containsEntry("surgeMultiplier", 1.0);
        assertThat(((Money) normal.get("subtotal")).value()).isEqualByComparingTo("90");
        assertThat(((Money) normal.get("totalFare")).value()).isEqualByComparingTo("100");

        Map<String, Object> surged = service.calculateFare("AUTO", 10, 10, 2.0);
        assertThat(((Money) surged.get("subtotal")).value()).isEqualByComparingTo("140");
        assertThat(((Money) surged.get("totalFare")).value()).isEqualByComparingTo("280");

        Map<String, Object> belowOne = service.calculateFare("AUTO", 10, 10, 0.2);
        assertThat(belowOne).containsEntry("surgeMultiplier", 1.0);
        assertThat(((Money) belowOne.get("totalFare")).value()).isEqualByComparingTo("140");
    }

    @Test
    void calculateFareForUnknownOrBlankVehicleTypeIsNotFound() {
        activeWith(new HashMap<>());
        for (String type : new String[] {"SPACESHIP", " ", null}) {
            assertThatThrownBy(() -> service.calculateFare(type, 1, 1, 1)).isInstanceOfSatisfying(riderException.class,
                    e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        }
    }
}
