package com.rider.pricingservice.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VehicleTypeCodesTest {

    @Test
    void legacyNamesAndTypedValuesMapToTheStoredCode() {
        assertThat(VehicleTypeCodes.normalize("Cab Economy")).isEqualTo(VehicleTypeCodes.CAB_ECONOMY);
        assertThat(VehicleTypeCodes.normalize(" cab-premium ")).isEqualTo(VehicleTypeCodes.CAB_PREMIUM);
        assertThat(VehicleTypeCodes.normalize("bike")).isEqualTo(VehicleTypeCodes.BIKE);
    }

    @Test
    void aTypeOnboardedInConfigIsAccepted() {
        assertThat(VehicleTypeCodes.normalize("suv_xl")).isEqualTo("SUV_XL");
        assertThat(VehicleTypeCodes.normalize("Mini Van 7")).isEqualTo("MINI_VAN_7");
    }

    @Test
    void displayNamesKeepTheOriginalFiveAndTitleCaseTheRest() {
        assertThat(VehicleTypeCodes.displayName("CAB_ECONOMY")).isEqualTo("Cab Economy");
        assertThat(VehicleTypeCodes.displayName("BATTERY_CAB")).isEqualTo("Battery Cab");
        assertThat(VehicleTypeCodes.displayName("BIKE")).isEqualTo("Bike");
        assertThat(VehicleTypeCodes.displayName("SUV_XL")).isEqualTo("Suv Xl");
        assertThat(VehicleTypeCodes.displayName(null)).isNull();
    }

    @Test
    void blankIsNullAndAMalformedCodeIsRejected() {
        assertThat(VehicleTypeCodes.normalize(null)).isNull();
        assertThat(VehicleTypeCodes.normalize("  ")).isNull();
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("not a code!")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown vehicle type");
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("A")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("1BAD")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("X".repeat(31))).isInstanceOf(IllegalArgumentException.class);
    }
}
