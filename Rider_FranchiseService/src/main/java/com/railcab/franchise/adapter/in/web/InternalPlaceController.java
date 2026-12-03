package com.railcab.franchise.adapter.in.web;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.PlaceLocateUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Service-to-service: the place of a map point (docs/FRANCHISE_PLAN.md, build contract "Locate"). Reachable with the shared
 * {@code X-Rider-Service-Token} only; not in the gateway's privilege catalogue. The organization (whose operating cities say which
 * city contains the point) is a required query parameter or {@code X-Tenant-Id} header, never a silent default.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/places")
@Tag(name = "Places (internal)", description = "The place containing a map point.")
public class InternalPlaceController {

    private final PlaceLocateUseCase places;

    public InternalPlaceController(PlaceLocateUseCase places) {
        this.places = places;
    }

    /** The answer: the place and its path, the place first and the top (state) last. */
    public record LocatedPlaceResponse(String locationId, LocationType type, String name, List<String> path) {
    }

    @Operation(summary = "The deepest place containing a point",
            description = "Approximation (places have no boundaries): the city containing the point comes from the organization's "
                    + "operating cities; below it, the deepest active place whose centre (latitude, longitude, radius_m from the places "
                    + "import, or the type's default radius) covers the point, the nearest centre relative to its radius winning at each "
                    + "level. 404 when no place matches. Idempotent read.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Place found"),
            @ApiResponse(responseCode = "400", description = "Coordinates missing or not on Earth, or no organization"),
            @ApiResponse(responseCode = "404", description = "No place contains the point")
    })
    @GetMapping("/locate")
    public ResponseEntity<CommonResponseObject> locate(@RequestParam double lat, @RequestParam double lng,
                                                       @RequestParam(required = false) String tenantId,
                                                       @RequestHeader(value = WebConstants.TENANT_HEADER, required = false) String tenantHeader) {
        String tenant = tenantId != null && !tenantId.isBlank() ? tenantId.trim()
                : tenantHeader != null && !tenantHeader.isBlank() ? tenantHeader.trim() : null;
        if (tenant == null) {
            throw FranchiseException.invalid("Organization is required (tenantId or " + WebConstants.TENANT_HEADER + ")");
        }
        return places.locate(tenant, lat, lng, null)
                .map(p -> ResponseEntity.ok(CommonResponseObject.success(new LocatedPlaceResponse(p.locationId(), p.type(), p.name(), p.path()))))
                .orElseThrow(() -> FranchiseException.notFound(WebConstants.NO_PLACE_AT_POINT));
    }
}
