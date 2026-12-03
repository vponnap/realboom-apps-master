package com.railcab.franchise.adapter.in.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.LocationRequests.LocationImportRequest;
import com.railcab.franchise.adapter.in.web.LocationRequests.LocationRequest;
import com.railcab.franchise.adapter.in.web.LocationRequests.LocationResponse;
import com.railcab.franchise.adapter.in.web.LocationRequests.LocationStatusRequest;
import com.railcab.franchise.application.LocationImportUseCase;
import com.railcab.franchise.application.LocationUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationCsvParser;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRules;
import com.railcab.franchise.domain.location.LocationType;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * The shared locations reference (states, districts, cities, ... ) the franchise plans are set for. Locations are platform-wide
 * reference data: every organization sees the same places; the caller's organization is used for the audit trail only. Who may
 * call each endpoint is decided by the gateway privilege catalogue.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/locations")
@Tag(name = "Franchise locations", description = "Shared places (state, district, city, ...) for franchise plans, with CSV import.")
public class LocationController {

    private final LocationUseCase useCase;
    private final LocationImportUseCase importer;
    private final CommonRequestMapper requestMapper;

    public LocationController(LocationUseCase useCase, LocationImportUseCase importer, CommonRequestMapper requestMapper) {
        this.useCase = useCase;
        this.importer = importer;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List or search places", description = "Filters are optional: countryCode, type, level (REGION, URBAN, LOCAL), parentId (direct children), active, usable (active and under active parents only) and q (part of the name or code). Paged (size capped at 100), ordered by display order, name, id.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String countryCode, @RequestParam(required = false) String type,
                                     @RequestParam(required = false) String level, @RequestParam(required = false) String parentId,
                                     @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "false") boolean usable,
                                     @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        LocationFilter filter = new LocationFilter(blankToNull(countryCode) == null ? null : LocationRules.country(countryCode),
                EnumParser.parseOrNull(LocationType.class, type, "type"), EnumParser.parseOrNull(LocationLevel.class, level, "level"),
                blankToNull(parentId), active, usable, blankToNull(q));
        return CommonResponseObject.success(useCase.search(filter, new Paging.Query(page, size)).map(LocationResponse::of));
    }

    @Operation(summary = "Get a place")
    @GetMapping("/{id}")
    public CommonResponseObject get(@PathVariable String id) {
        return CommonResponseObject.success(LocationResponse.of(useCase.get(id)));
    }

    @Operation(summary = "List the places directly under a place", description = "For cascading pickers (state, then district, then city). By default only usable places (active, under an active parent); includeInactive=true lists all, for the admin screen. q narrows by name or code. Paged.")
    @GetMapping("/{id}/children")
    public CommonResponseObject children(@PathVariable String id, @RequestParam(defaultValue = "false") boolean includeInactive,
                                         @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(useCase.children(id, includeInactive, blankToNull(q), new Paging.Query(page, size))
                .map(LocationResponse::of));
    }

    @Operation(summary = "Add a place", description = "409 when the country, type and code are taken. The parent must be a type the place's type accepts, in the same country. Payload is a LocationRequest.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject body) {
        LocationRequest r = requestMapper.requireRequestObject(body, LocationRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(LocationResponse.of(
                useCase.create(CallerContext.tenant(), CallerContext.userId(), command(r)))));
    }

    @Operation(summary = "Change a place", description = "Name, code, parent, active and display order; version is required (409 when someone else changed it). Deactivating a place that franchise plans use is refused with 409. Payload is a LocationRequest.")
    @PutMapping("/{id}")
    public CommonResponseObject update(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        LocationRequest r = requestMapper.requireRequestObject(body, LocationRequest.class);
        return CommonResponseObject.success(LocationResponse.of(useCase.update(CallerContext.tenant(), CallerContext.userId(), id, command(r))));
    }

    @Operation(summary = "Activate or deactivate a place", description = "A deactivated place and everything under it disappears from pickers. 409 when franchise plans use the place. Payload is a LocationStatusRequest.")
    @PutMapping("/{id}/status")
    public CommonResponseObject setStatus(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        LocationStatusRequest r = requestMapper.requireRequestObject(body, LocationStatusRequest.class);
        return CommonResponseObject.success(LocationResponse.of(
                useCase.setActive(CallerContext.tenant(), CallerContext.userId(), id, r.active(), r.version())));
    }

    @Operation(summary = "Import places from CSV or rows", description = "Columns: country_code,type,code,name,parent_type,parent_code,active. Everything is validated first; with errors nothing is written. dryRun=true only reports. Upserts by country, type and code, so it is safe to repeat. At most 5000 rows per import. Payload is a LocationImportRequest (csv or rows). The answer is 200 with applied=false and the per-row errors when the rows are wrong.")
    @PostMapping("/imports")
    public CommonResponseObject importPlaces(@Valid @RequestBody CommonRequestObject body) {
        LocationImportRequest r = requestMapper.requireRequestObject(body, LocationImportRequest.class);
        boolean dryRun = Boolean.TRUE.equals(r.dryRun());
        boolean hasCsv = r.csv() != null && !r.csv().isBlank();
        boolean hasRows = r.rows() != null && !r.rows().isEmpty();
        if (hasCsv == hasRows) {
            throw FranchiseException.invalid("Give either csv or rows");
        }
        if (hasCsv) {
            return CommonResponseObject.success(importer.importCsv(CallerContext.tenant(), CallerContext.userId(), r.csv(), dryRun));
        }
        List<LocationCsvParser.Row> rows = new java.util.ArrayList<>();
        for (int i = 0; i < r.rows().size(); i++) {
            LocationRequests.ImportRowRequest row = r.rows().get(i);
            rows.add(new LocationCsvParser.Row(i + 1, i + 1, nz(row.countryCode()), nz(row.type()), nz(row.code()), nz(row.name()),
                    nz(row.parentType()), nz(row.parentCode()), nz(row.active()), nz(row.latitude()), nz(row.longitude()), nz(row.radiusM())));
        }
        return CommonResponseObject.success(importer.importRows(CallerContext.tenant(), CallerContext.userId(), rows, dryRun));
    }

    private static LocationUseCase.Command command(LocationRequest r) {
        return new LocationUseCase.Command(r.countryCode(), r.type(), r.code(), r.name(), blankToNull(r.parentId()), r.active(), r.sortOrder(), r.version());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String nz(String value) {
        return value == null ? "" : value.trim();
    }
}
