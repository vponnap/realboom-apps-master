package com.rider.pricingservice.controller;

import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.ZoneType;
import com.rider.pricingservice.repository.GeoZoneRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The new internal endpoints against the real schema (H2 with the V6/V7 migrations): service token required, the
 * organization from X-Tenant-Id, the {status, object, errorMsg} envelope, and organization A's zones never shown or
 * changed for organization B.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InternalGeoZoneControllerTest {

    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String TOKEN = "test-service-token";
    private static final String TENANT = "X-Tenant-Id";
    private static final String BASE = "/api/v1/internal/pricing/geo-zones";

    @Autowired private MockMvc mockMvc;
    @Autowired private GeoZoneRepository repository;

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
    }

    private GeoZoneEntity save(String id, String tenant, String city) {
        GeoZoneEntity z = new GeoZoneEntity();
        z.setId(id);
        z.setName("Zone " + id);
        z.setCity(city);
        List<double[]> polygon = new ArrayList<>();
        polygon.add(new double[]{17.39, 78.47});
        polygon.add(new double[]{17.39, 78.49});
        polygon.add(new double[]{17.41, 78.49});
        z.setPolygonCoordinates(polygon);
        z.setTenantId(tenant);
        z.setZoneType(ZoneType.AIRPORT);
        z.setPickupFee(new BigDecimal("50.00"));
        z.setVehicleTypes(new ArrayList<>(List.of("BIKE", "AUTO")));
        z.setQueueEnabled(true);
        z.setPriority(4);
        z.setCreatedAt(Instant.now());
        z.setUpdatedAt(Instant.now());
        GeoZoneEntity saved = repository.save(z);
        // A direct repository save gets a currency for every amount that is set (V8 checks), none for the missing override.
        GeoZoneEntity stored = repository.findById(id).orElseThrow();
        assertThat(stored.getPickupFeeCurrency()).isEqualTo("INR");
        assertThat(stored.getBaseFareOverrideCurrency()).isEqualTo("INR");
        assertThat(stored.getPerKmOverrideCurrency()).isNull();
        return saved;
    }

    @Test
    void zoneListNeedsTheServiceTokenAndShowsOnlyTheOrganizationsZones() throws Exception {
        save("a1", "org-a", "HYD");
        save("a2", "org-a", "BLR");
        save("b1", "org-b", "HYD");
        save("s1", null, "HYD");

        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());

        mockMvc.perform(get(BASE).param("cityCode", "hyd").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object", hasSize(2)))
                .andExpect(jsonPath("$.object[0].id").value("a1"))
                .andExpect(jsonPath("$.object[0].zoneType").value("AIRPORT"))
                .andExpect(jsonPath("$.object[0].queueEnabled").value(true))
                .andExpect(jsonPath("$.object[0].vehicleTypes[1]").value("AUTO"))
                .andExpect(jsonPath("$.object[1].id").value("s1"));

        mockMvc.perform(get(BASE).header(TOKEN_HEADER, TOKEN).header(TENANT, "org-b"))
                .andExpect(jsonPath("$.object[*].id").value(org.hamcrest.Matchers.containsInAnyOrder("b1", "s1")));
    }

    @Test
    void surgeOverrideSetListAndClearWithTenantIsolation() throws Exception {
        save("a1", "org-a", "HYD");
        String body = "{\"multiplier\":1.8,\"expiresAt\":\"2099-01-01T00:00:00Z\",\"setBy\":\"admin-1\"}";

        mockMvc.perform(put(BASE + "/a1/surge-override").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-b")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(false));

        mockMvc.perform(put(BASE + "/a1/surge-override").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-a")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.zoneId").value("a1"))
                .andExpect(jsonPath("$.object.multiplier").value(1.8))
                .andExpect(jsonPath("$.object.active").value(true));

        mockMvc.perform(get(BASE + "/surge-overrides").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-a"))
                .andExpect(jsonPath("$.object", hasSize(1)))
                .andExpect(jsonPath("$.object[0].setBy").value("admin-1"));
        mockMvc.perform(get(BASE + "/surge-overrides").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-b"))
                .andExpect(jsonPath("$.object", hasSize(0)));

        mockMvc.perform(put(BASE + "/a1/surge-override").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-a")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"multiplier\":25}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value(org.hamcrest.Matchers.containsString("multiplier")));

        mockMvc.perform(delete(BASE + "/a1/surge-override").header(TOKEN_HEADER, TOKEN).header(TENANT, "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.active").value(false));
        assertThat(repository.findById("a1").orElseThrow().getSurgeMultiplier()).isNull();
    }

    @Test
    void longPickupFeeEndpointAnswersInTheEnvelopeAndValidates() throws Exception {
        mockMvc.perform(post("/api/v1/internal/pricing/long-pickup-fee").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cityCode\":\"HYD\",\"vehicleType\":\"BIKE\",\"pickupDistanceKm\":12.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.fee.value").value(0.0))
                .andExpect(jsonPath("$.object.fee.code").value("INR"))
                .andExpect(jsonPath("$.object.freeKm").value(0));

        mockMvc.perform(post("/api/v1/internal/pricing/long-pickup-fee").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pickupDistanceKm\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Autowired private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Test
    void publicZoneBodyAcceptsTheNewFieldsAndAVehicleListOrCommaString() throws Exception {
        com.rider.pricingservice.dto.GeoZoneRequest list = objectMapper.readValue(
                "{\"name\":\"n\",\"zoneType\":\"MALL\",\"pickupFee\":10.5,\"dropFee\":2,\"vehicleTypes\":[\"BIKE\",\"AUTO\"],"
                        + "\"pickupAllowed\":false,\"priority\":3,\"queueEnabled\":true}",
                com.rider.pricingservice.dto.GeoZoneRequest.class);
        assertThat(list.getVehicleTypes()).containsExactly("BIKE", "AUTO");
        assertThat(list.getPickupAllowed()).isFalse();
        assertThat(list.getPriority()).isEqualTo(3);

        com.rider.pricingservice.dto.GeoZoneRequest single = objectMapper.readValue(
                "{\"name\":\"n\",\"vehicleTypes\":\"BIKE,AUTO\"}", com.rider.pricingservice.dto.GeoZoneRequest.class);
        assertThat(single.getVehicleTypes()).containsExactly("BIKE,AUTO");
    }
}
