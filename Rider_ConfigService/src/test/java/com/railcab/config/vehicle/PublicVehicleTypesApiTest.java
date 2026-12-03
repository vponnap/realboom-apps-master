package com.railcab.config.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import javax.crypto.SecretKey;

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

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * {@code GET /api/v1/config/public/vehicle-types}: open to the apps, only the types available (by default or in the asked city),
 * a slim view without admin fields, an organization's own types only for that organization, and a private cache.
 */
class PublicVehicleTypesApiTest extends ConfigIntegrationTest {

    private static final String PATH = "/api/v1/config/public/vehicle-types";

    @Autowired
    private VehicleTypeService vehicleTypes;
    @Autowired
    private VehicleTypeRepository repository;

    @BeforeEach
    void catalogue() {
        jdbc.update("delete from config_vehicle_type_city");
        jdbc.update("delete from config_vehicle_type");
        callerIs(null);
        repository.save(shared("AUTO", "Auto", VehicleCategory.THREE_WHEELER, 3, 30, true));
        repository.save(shared("BIKE", "Bike", VehicleCategory.TWO_WHEELER, 1, 10, true));
        repository.save(shared("CAB_XL", "Cab XL", VehicleCategory.FOUR_WHEELER, 6, 20, false));
        callerIs("org-a");
        vehicleTypes.create(new CreateVehicleTypeRequest("SUV_A", "Org A SUV", "FOUR_WHEELER", 7, null, null, 40, null), "admin-a");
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

    private static ConfigVehicleType shared(String code, String name, VehicleCategory category, int capacity, int order, boolean active) {
        ConfigVehicleType type = new ConfigVehicleType();
        type.setCode(code);
        type.setName(name);
        type.setCategory(category);
        type.setPassengerCapacity(capacity);
        type.setSortOrder(order);
        type.setActive(active);
        return type;
    }

    private static String orgToken(String tenantId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject("customer-1").claim("role", "CUSTOMER").claim("tenantId", tenantId)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    private Reply asOrg(String tenantId, String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + orgToken(tenantId)), null);
    }

    private static List<String> codes(Reply reply) {
        return StreamSupport.stream(reply.object().spliterator(), false).map(n -> n.get("code").asText()).toList();
    }

    @Test
    void anAnonymousCallerGetsTheSharedTypesThatAreOnByDefaultInTheOrderTheAppsListThem() {
        Reply reply = anonymous("GET", PATH);

        assertThat(reply.status()).isEqualTo(200);
        assertThat(codes(reply)).containsExactly("BIKE", "AUTO");
    }

    @Test
    void theViewCarriesOnlyWhatTheAppsNeedAndNoAdminFields() {
        JsonNode auto = anonymous("GET", PATH).object().get(1);

        assertThat(auto.get("code").asText()).isEqualTo("AUTO");
        assertThat(auto.get("name").asText()).isEqualTo("Auto");
        assertThat(auto.get("category").asText()).isEqualTo("THREE_WHEELER");
        assertThat(auto.get("passengerCapacity").asInt()).isEqualTo(3);
        assertThat(auto.get("airConditioned").asBoolean()).isFalse();
        assertThat(auto.get("sortOrder").asInt()).isEqualTo(30);
        assertThat(auto.fieldNames()).toIterable().containsExactlyInAnyOrder(
                "code", "name", "category", "passengerCapacity", "airConditioned", "icon", "sortOrder");
    }

    @Test
    void aCitySwitchChangesWhatThatCitySeesInBothDirectionsAndOtherCitiesKeepTheDefault() {
        callerIs(null);
        vehicleTypes.setCitySwitch("CAB_XL", "BLR", new CitySwitchRequest(true), "admin-1");
        vehicleTypes.setCitySwitch("AUTO", "DEL", new CitySwitchRequest(false), "admin-1");
        SecurityContextHolder.clearContext();

        assertThat(codes(anonymous("GET", PATH + "?city=BLR"))).containsExactly("BIKE", "CAB_XL", "AUTO");
        assertThat(codes(anonymous("GET", PATH + "?city=DEL"))).containsExactly("BIKE");
        assertThat(codes(anonymous("GET", PATH))).containsExactly("BIKE", "AUTO");
    }

    @Test
    void anUnknownCityIsNotFound() {
        assertThat(anonymous("GET", PATH + "?city=ZZZ").status()).isEqualTo(404);
    }

    @Test
    void anOrganizationSeesItsOwnTypesPlusTheSharedOnesAndAnotherOrganizationDoesNot() {
        assertThat(codes(asOrg("org-a", PATH))).containsExactly("BIKE", "AUTO", "SUV_A");
        assertThat(codes(asOrg("org-b", PATH))).containsExactly("BIKE", "AUTO");
        assertThat(codes(anonymous("GET", PATH))).doesNotContain("SUV_A");
    }

    @Test
    void theAnswerIsCachedByTheAppOnlyBecauseItDependsOnTheOrganization() {
        Reply reply = asOrg("org-a", PATH);

        assertThat(reply.headers().firstValue("Cache-Control").orElse("")).contains("private").contains("max-age=");
        // header names are case-insensitive, and the server may lower-case the one it adds
        assertThat(reply.headers().firstValue("Vary").orElse("")).containsIgnoringCase("Authorization");
    }
}
