package com.railcab.franchise.adapter.in.web;

import java.time.Instant;
import java.util.List;

import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request and response shapes of the locations API (requests travel inside the standard CommonRequestObject envelope). */
public final class LocationRequests {
    private LocationRequests() {
    }

    /**
     * A place to add or change. On update only {@code name}, {@code code}, {@code parentId}, {@code active} and {@code sortOrder} can
     * change (country and type are fixed) and {@code version} is required; a missing parentId keeps the parent.
     */
    public record LocationRequest(
            @Size(max = 2) String countryCode,
            @Size(max = 20) String type,
            @Size(max = LocationConstants.MAX_CODE_LENGTH) String code,
            @Size(max = LocationConstants.MAX_NAME_LENGTH) String name,
            @Size(max = 64) String parentId,
            Boolean active,
            @Min(0) @Max(LocationConstants.MAX_SORT_ORDER) Integer sortOrder,
            Long version) {
    }

    /** Activates or deactivates a place. */
    public record LocationStatusRequest(@NotNull Boolean active, Long version) {
    }

    /** One import row as JSON (the same columns as the CSV). */
    public record ImportRowRequest(
            @Size(max = 10) String countryCode,
            @Size(max = 30) String type,
            @Size(max = 200) String code,
            @Size(max = 500) String name,
            @Size(max = 30) String parentType,
            @Size(max = 200) String parentCode,
            @Size(max = 10) String active,
            @Size(max = 30) String latitude,
            @Size(max = 30) String longitude,
            @Size(max = 10) String radiusM) {

        /** A row without a centre. */
        public ImportRowRequest(String countryCode, String type, String code, String name, String parentType, String parentCode, String active) {
            this(countryCode, type, code, name, parentType, parentCode, active, null, null, null);
        }
    }

    /** An import: give {@code csv} (the file's text) or {@code rows}, not both. {@code dryRun} (default false) only reports. */
    public record LocationImportRequest(
            String csv,
            @Size(max = LocationConstants.IMPORT_MAX_ROWS) List<@Valid ImportRowRequest> rows,
            Boolean dryRun) {
    }

    /** A place as the API shows it. */
    public record LocationResponse(String id, String countryCode, LocationType type, LocationLevel level, int levelNumber, String code,
                                   String name, String parentId, LocationRef parent, boolean active, int sortOrder, long version,
                                   Instant createdAt, Instant updatedAt) {

        public static LocationResponse of(Location l) {
            return new LocationResponse(l.id(), l.countryCode(), l.type(), l.level(), l.level().number(), l.code(), l.name(), l.parentId(),
                    l.parent(), l.active(), l.sortOrder(), l.version(), l.createdAt(), l.updatedAt());
        }
    }
}
