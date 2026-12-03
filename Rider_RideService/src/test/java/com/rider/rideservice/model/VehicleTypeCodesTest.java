package com.rider.rideservice.model;

import com.rider.rideservice.shared.exception.BookingException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VehicleTypeCodesTest {

    @Test
    void storedEnumNamesAndDisplayNamesBothMapToTheSameStoredCode() {
        assertThat(VehicleTypeCodes.normalize("CAB_ECONOMY")).isEqualTo("CAB_ECONOMY");
        assertThat(VehicleTypeCodes.normalize("Cab Economy")).isEqualTo("CAB_ECONOMY");
        assertThat(VehicleTypeCodes.normalize(" battery-cab ")).isEqualTo("BATTERY_CAB");
        assertThat(VehicleTypeCodes.normalize("bike")).isEqualTo("BIKE");
    }

    @Test
    void aTypeOnboardedInConfigIsAccepted() {
        assertThat(VehicleTypeCodes.normalize("suv_xl")).isEqualTo("SUV_XL");
        assertThat(VehicleTypeCodes.normalize("Mini Van 7")).isEqualTo("MINI_VAN_7");
    }

    @Test
    void blankIsTheDefaultTypeAsABookingWithoutOneAlwaysWas() {
        assertThat(VehicleTypeCodes.normalize(null)).isEqualTo("CAB_ECONOMY");
        assertThat(VehicleTypeCodes.normalize("  ")).isEqualTo("CAB_ECONOMY");
    }

    @Test
    void aMalformedCodeIsRefused() {
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("not a code!")).isInstanceOf(BookingException.class)
                .hasMessageContaining("Unknown vehicle type");
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("A")).isInstanceOf(BookingException.class);
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("1BAD")).isInstanceOf(BookingException.class);
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("X".repeat(31))).isInstanceOf(BookingException.class);
    }
}
