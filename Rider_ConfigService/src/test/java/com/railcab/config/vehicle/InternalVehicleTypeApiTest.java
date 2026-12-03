package com.railcab.config.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.security.AuthPrincipal;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CitySwitchRequest;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CreateVehicleTypeRequest;
import com.railcab.config.vehicle.model.VehicleCategory;
import com.railcab.config.vehicle.persistence.ConfigVehicleType;
import com.railcab.config.vehicle.repository.VehicleTypeRepository;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * {@code GET /internal/vehicle-types}: service credential only, the types of the forwarded organization plus the shared
 * ones, an organization's own types never visible to another, switched-off types still listed (they exist), and with
 * a {@code cityCode} the per-city availability.
 */
class InternalVehicleTypeApiTest extends ConfigIntegrationTest {

    private static final String PATH = "/api/v1/config/internal/vehicle-types";

    @Autowired
    private VehicleTypeService vehicleTypes;
    @Autowired
    private VehicleTypeRepository repository;

    @BeforeEach
    void catalogue() {
        jdbc.update("delete from config_vehicle_type_city");
        jdbc.update("delete from config_vehicle_type");
        callerIs(null);
        repository.save(shared("BIKE", true));
        repository.save(shared("OLD_AUTO", false));
        callerIs("org-a");
        vehicleTypes.create(new CreateVehicleTypeRequest("SUV_XL", "Family SUV", "FOUR_WHEELER", 6, null, null, null, null), "admin-a");
        callerIs("org-b");
        vehicleTypes.create(new CreateVehicleTypeRequest("VAN_B", "Org B van", "FOUR_WHEELER", 8, null, null, null, null), "admin-b");
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin-1", tenantId, false), null, List.of()));
    }

    private static ConfigVehicleType shared(String code, boolean active) {
        ConfigVehicleType type = new ConfigVehicleType();
        type.setCode(code);
        type.setName(code);
        type.setCategory(VehicleCategory.FOUR_WHEELER);
        type.setPassengerCapacity(4);
        type.setSortOrder(0);
        type.setActive(active);
        return type;
    }

    private Reply service(String tenantId) {
        return service(tenantId, PATH);
    }

    private Reply service(String tenantId, String path) {
        return call("GET", path, tenantId == null ? Map.of("X-Rider-Service-Token", SERVICE_TOKEN)
                : Map.of("X-Rider-Service-Token", SERVICE_TOKEN, "X-Tenant-Id", tenantId), null);
    }

    private static List<String> texts(JsonNode list) {
        return StreamSupport.stream(list.spliterator(), false).map(n -> n.get("code").asText()).toList();
    }

    private static JsonNode row(JsonNode list, String code) {
        return StreamSupport.stream(list.spliterator(), false).filter(n -> code.equals(n.get("code").asText())).findFirst().orElseThrow();
    }

    @Test
    void needsTheServiceCredential() {
        assertThat(anonymous("GET", PATH).status()).isEqualTo(401);
        assertThat(call("GET", PATH, Map.of("X-Rider-Service-Token", "wrong"), null).status()).isEqualTo(401);
    }

    @Test
    void listsTheForwardedOrganizationsTypesPlusSharedOnes() {
        Reply a = service("org-a");
        assertThat(a.status()).isEqualTo(200);
        assertThat(texts(a.object())).containsExactlyInAnyOrder("BIKE", "OLD_AUTO", "SUV_XL");
    }

    @Test
    void anOrganizationsOwnTypesAreInvisibleToAnother() {
        assertThat(texts(service("org-b").object())).containsExactlyInAnyOrder("BIKE", "OLD_AUTO", "VAN_B")
                .doesNotContain("SUV_XL");
        assertThat(texts(service("org-a").object())).doesNotContain("VAN_B");
    }

    @Test
    void eachRowCarriesCodeNameCategoryCapacityAndTheDefaultActiveFlag() {
        JsonNode list = service("org-a").object();
        JsonNode suv = row(list, "SUV_XL");
        assertThat(suv.get("name").asText()).isEqualTo("Family SUV");
        assertThat(suv.get("category").asText()).isEqualTo("FOUR_WHEELER");
        assertThat(suv.get("passengerCapacity").asInt()).isEqualTo(6);
        assertThat(suv.get("active").asBoolean()).isTrue();
        assertThat(row(list, "OLD_AUTO").get("active").asBoolean()).isFalse();
        assertThat(suv.has("createdBy")).isFalse();
        assertThat(suv.get("availableInCity").isNull()).isTrue();
    }

    @Test
    void withACityEachRowSaysWhetherTheTypeIsAvailableThereAndSwitchedOffTypesStayListed() {
        callerIs("org-a");
        vehicleTypes.setCitySwitch("OLD_AUTO", "BLR", new CitySwitchRequest(true), "admin-a");
        vehicleTypes.setCitySwitch("BIKE", "BLR", new CitySwitchRequest(false), "admin-a");
        SecurityContextHolder.clearContext();

        JsonNode list = service("org-a", PATH + "?cityCode=BLR").object();
        assertThat(texts(list)).containsExactlyInAnyOrder("BIKE", "OLD_AUTO", "SUV_XL");
        assertThat(row(list, "OLD_AUTO").get("availableInCity").asBoolean()).isTrue();
        assertThat(row(list, "BIKE").get("availableInCity").asBoolean()).isFalse();
        assertThat(row(list, "SUV_XL").get("availableInCity").asBoolean()).isTrue();
        // another organization's switches never change what org-b sees
        assertThat(row(service("org-b", PATH + "?cityCode=BLR").object(), "BIKE").get("availableInCity").asBoolean()).isTrue();
    }

    @Test
    void anUnknownCityIsRejected() {
        assertThat(service("org-a", PATH + "?cityCode=NOPE").status()).isGreaterThanOrEqualTo(400);
    }

    @Test
    void withoutAnOrganizationOnlySharedTypesAreServed() {
        assertThat(texts(service(null).object())).containsExactlyInAnyOrder("BIKE", "OLD_AUTO");
    }
}
