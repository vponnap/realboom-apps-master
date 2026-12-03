package com.rider.dispatchservice.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.driver.model.DriverEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VehicleTypeCodesTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void displayNamesAndTypedValuesMapToTheStoredCode() {
        assertThat(VehicleTypeCodes.normalize("Cab Economy")).isEqualTo(VehicleTypeCodes.CAB_ECONOMY);
        assertThat(VehicleTypeCodes.normalize(" battery-cab ")).isEqualTo(VehicleTypeCodes.BATTERY_CAB);
        assertThat(VehicleTypeCodes.normalize("bike")).isEqualTo(VehicleTypeCodes.BIKE);
    }

    @Test
    void aTypeOnboardedInConfigIsAccepted() {
        assertThat(VehicleTypeCodes.normalize("suv_xl")).isEqualTo("SUV_XL");
        assertThat(VehicleTypeCodes.normalize("Suv Xl")).isEqualTo("SUV_XL");
    }

    @Test
    void blankIsNullAndAMalformedCodeIsRejected() {
        assertThat(VehicleTypeCodes.normalize(null)).isNull();
        assertThat(VehicleTypeCodes.normalize("  ")).isNull();
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("not a code!")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown vehicle type");
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("1BAD")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VehicleTypeCodes.normalize("X".repeat(31))).isInstanceOf(IllegalArgumentException.class);
        assertThat(VehicleTypeCodes.normalizeOrNull("not a code!")).isNull();
        assertThat(VehicleTypeCodes.normalizeOrNull("bike")).isEqualTo("BIKE");
    }

    @Test
    void displayNamesKeepTheNamesTheFiveOriginalTypesHadOnTheWire() {
        assertThat(VehicleTypeCodes.displayName("BIKE")).isEqualTo("Bike");
        assertThat(VehicleTypeCodes.displayName("AUTO")).isEqualTo("Auto");
        assertThat(VehicleTypeCodes.displayName("CAB_ECONOMY")).isEqualTo("Cab Economy");
        assertThat(VehicleTypeCodes.displayName("CAB_PREMIUM")).isEqualTo("Cab Premium");
        assertThat(VehicleTypeCodes.displayName("BATTERY_CAB")).isEqualTo("Battery Cab");
        assertThat(VehicleTypeCodes.displayName(null)).isNull();
    }

    @Test
    void requestsAcceptTheCodeOrTheDisplayNameAndRejectAMalformedType() throws Exception {
        assertThat(mapper.readValue("{\"vehicleType\":\"Cab Economy\"}", SearchDispatchRequest.class).getVehicleType())
                .isEqualTo("CAB_ECONOMY");
        assertThat(mapper.readValue("{\"vehicleType\":\"SUV_XL\"}", SearchDispatchRequest.class).getVehicleType())
                .isEqualTo("SUV_XL");
        assertThat(mapper.readValue("{\"vehicleType\":\"Bike\"}", RideDetails.class).getVehicleType()).isEqualTo("BIKE");
        assertThatThrownBy(() -> mapper.readValue("{\"vehicleType\":\"not a code!\"}", SearchDispatchRequest.class))
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aDriverCachedByAnEarlierVersionWithTheDisplayNameIsReadBackAsTheCode() throws Exception {
        DriverEntity cached = mapper.readValue("{\"id\":\"d1\",\"vehicleType\":\"Cab Economy\"}", DriverEntity.class);

        assertThat(cached.getVehicleType()).isEqualTo("CAB_ECONOMY");
    }
}
