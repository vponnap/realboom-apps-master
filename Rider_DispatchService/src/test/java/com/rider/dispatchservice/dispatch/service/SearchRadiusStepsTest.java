package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchRadiusStepsTest {

    @Test
    void parse_acceptsOneToSixAscendingStepsInRange() {
        assertThat(SearchRadiusSteps.parse("[0.5]")).hasValueSatisfying(s -> assertThat(s).containsExactly(0.5));
        assertThat(SearchRadiusSteps.parse("[1,2,3,4,5,50]")).isPresent();
        assertThat(SearchRadiusSteps.parse("[1,2,3,4,5,6,7]")).isEmpty();
        assertThat(SearchRadiusSteps.parse("[50.5]")).isEmpty();
        assertThat(SearchRadiusSteps.parse("[2, 1]")).isEmpty();
        assertThat(SearchRadiusSteps.parse("[1, null]")).isEmpty();
        assertThat(SearchRadiusSteps.parse("[")).isEmpty();
        assertThat(SearchRadiusSteps.parse(null)).isEmpty();
    }

    @Test
    void forVehicleType_matchesNameOrDisplayNameIgnoringCase() {
        String json = "{\"bike\":[2,4],\"Battery Cab\":[3]}";

        assertThat(SearchRadiusSteps.forVehicleType(json, VehicleTypeCodes.BIKE).steps()).containsExactly(2.0, 4.0);
        assertThat(SearchRadiusSteps.forVehicleType(json, VehicleTypeCodes.BATTERY_CAB).steps()).containsExactly(3.0);
        assertThat(SearchRadiusSteps.forVehicleType(json, VehicleTypeCodes.AUTO))
                .satisfies(e -> {
                    assertThat(e.valid()).isTrue();
                    assertThat(e.steps()).isNull();
                });
        assertThat(SearchRadiusSteps.forVehicleType(json, null).valid()).isTrue();
        assertThat(SearchRadiusSteps.forVehicleType("{\"BIKE\":\"far\"}", VehicleTypeCodes.BIKE).valid()).isFalse();
        assertThat(SearchRadiusSteps.forVehicleType(null, VehicleTypeCodes.BIKE).valid()).isFalse();
    }

    @Test
    void forVehicleType_matchesATypeOnboardedInConfigByCodeOrDisplayName() {
        String json = "{\"suv_xl\":[3,6],\"Mini Van\":[4],\"not a code!\":[9]}";

        assertThat(SearchRadiusSteps.forVehicleType(json, "SUV_XL").steps()).containsExactly(3.0, 6.0);
        assertThat(SearchRadiusSteps.forVehicleType(json, "MINI_VAN").steps()).containsExactly(4.0);
        assertThat(SearchRadiusSteps.forVehicleType(json, "BIKE").steps()).isNull();
    }

    @Test
    void capped_capsEveryStepAndKeepsEachRadiusOnce() {
        assertThat(SearchRadiusSteps.capped(new double[]{5, 10, 20}, 8)).containsExactly(5.0, 8.0);
        assertThat(SearchRadiusSteps.capped(new double[]{5, 10, 20}, 2)).containsExactly(2.0);
        assertThat(SearchRadiusSteps.capped(new double[]{5, 10, 20}, 20)).containsExactly(5.0, 10.0, 20.0);
    }
}
