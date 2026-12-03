package com.railcab.config.city.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response records of the city master API. */
public final class CityRequests {

    private CityRequests() {
    }

    /**
     * Body (requestObject) of {@code POST /cities}. The service-area fields are optional: a city without them simply
     * has no geography (no point maps to it). The boundary wins over centre + radius when both are given.
     */
    @Schema(description = "Create a city.")
    public record CreateCityRequest(
            @NotBlank @Size(min = 2, max = 20) @Schema(example = "BLR") String code,
            @NotBlank @Size(max = 100) @Schema(example = "Bengaluru") String name,
            @NotBlank @Size(max = 60) @Schema(example = "Asia/Kolkata") String timezone,
            @Schema(description = "METRO, TIER_2, TIER_3 or TOWN", example = "METRO") String tier,
            @DecimalMin("-90") @DecimalMax("90") @Schema(description = "Map centre latitude", example = "12.971599")
            BigDecimal centerLat,
            @DecimalMin("-180") @DecimalMax("180") @Schema(description = "Map centre longitude", example = "77.594566")
            BigDecimal centerLng,
            @DecimalMin("0.5") @DecimalMax("200")
            @Schema(description = "Fallback service area: circle around the centre, in km, used when no boundary is drawn",
                    example = "25") BigDecimal serviceRadiusKm,
            @Size(max = 500) @Schema(description = "Service-area polygon as [[lat,lng],...], 3 to 500 points")
            List<List<BigDecimal>> boundary,
            @Schema(description = "LIVE (default), PAUSED or COMING_SOON", example = "LIVE") String serviceStatus,
            @Size(max = 64) @Schema(description = "Optional Rider_FranchiseService location id (CITY/TOWN)") String locationId) {

        /** A city without a service area (the original three fields). */
        public CreateCityRequest(String code, String name, String timezone) {
            this(code, name, timezone, null, null, null, null, null, null, null);
        }
    }

    /**
     * Body (requestObject) of {@code PATCH /cities/{code}}; null fields are left unchanged. An empty {@code boundary}
     * list removes the drawn polygon, an empty {@code tier} or {@code locationId} clears it.
     */
    @Schema(description = "Change a city; fields left out stay as they are.")
    public record UpdateCityRequest(
            @Size(max = 100) String name,
            @Size(max = 60) String timezone,
            Boolean active,
            @Schema(description = "METRO, TIER_2, TIER_3 or TOWN; empty clears it") String tier,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal centerLat,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal centerLng,
            @DecimalMin("0.5") @DecimalMax("200") BigDecimal serviceRadiusKm,
            @Size(max = 500) @Schema(description = "Service-area polygon as [[lat,lng],...]; [] removes it")
            List<List<BigDecimal>> boundary,
            @Schema(description = "LIVE, PAUSED or COMING_SOON") String serviceStatus,
            @Size(max = 64) @Schema(description = "Rider_FranchiseService location id; empty clears it") String locationId) {

        /** A change of the original three fields only. */
        public UpdateCityRequest(String name, String timezone, Boolean active) {
            this(name, timezone, active, null, null, null, null, null, null, null);
        }
    }

    /** A city as returned by the API (list and detail). */
    public record CityView(String code, String name, String timezone, boolean active, String tier,
                           String serviceStatus, BigDecimal centerLat, BigDecimal centerLng,
                           BigDecimal serviceRadiusKm, List<List<BigDecimal>> boundary, String locationId,
                           String createdBy, String updatedBy, Instant createdAt, Instant updatedAt) {
    }

    /**
     * One city with a service area, as served to other services by {@code GET /internal/cities/service-areas}
     * (read by the shared {@code CityLocator}). {@code locationId} is the city's place in Rider_FranchiseService's
     * location reference (null when not linked); booking services use it to find the franchise covering the city.
     */
    public record ServiceAreaView(String code, String name, String tier, String timezone, String serviceStatus,
                                  BigDecimal centerLat, BigDecimal centerLng, BigDecimal serviceRadiusKm,
                                  List<List<BigDecimal>> boundary, String tenantId, String locationId) {
    }

    /** One effective setting value and where it came from (CITY, GLOBAL or DEFAULT). */
    public record EffectiveSettingView(String value, String source) {
    }

    /**
     * Answer of {@code GET /serviceability}: the city at a point (null fields when none), whether bookings are taken
     * there ({@code serviceable} = inside an active LIVE city) and the effective city-dependent settings.
     */
    public record ServiceabilityView(boolean serviceable, String cityCode, String cityName, String tier,
                                     String serviceStatus, String timezone,
                                     java.util.Map<String, EffectiveSettingView> settings) {
    }
}
