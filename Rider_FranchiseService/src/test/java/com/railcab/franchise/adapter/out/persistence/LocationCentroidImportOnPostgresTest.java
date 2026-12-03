package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.LocationImportService;
import com.railcab.franchise.application.LocationImportUseCase.Result;
import com.railcab.franchise.application.LocationImportUseCase.RowError;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.location.PlaceCentroid;

/**
 * The places import carries each place's approximate centre (V25): latitude and longitude together, an optional radius, a re-import
 * of the same centre changes nothing, a new centre counts as an update, and wrong values are row errors with nothing written.
 */
class LocationCentroidImportOnPostgresTest extends LocationTestSupport {

    private static final String HEADER = "country_code,type,code,name,parent_type,parent_code,active,latitude,longitude,radius_m\n";
    private static final String GOOD = HEADER
            + "IN,STATE,AP,Andhra Pradesh,,,,15.9129,79.7400,\n"
            + "IN,CITY,VJW-AP,Vijayawada,STATE,AP,,16.5062,80.6480,15000\n"
            + "IN,WARD,VJW-W12,Ward 12,CITY,VJW-AP,,,,\n";

    private JdbcPlaceGeometryStore geometry;
    private LocationImportService importer;

    @BeforeEach
    void withCentres() {
        geometry = new JdbcPlaceGeometryStore(db.jdbc(), com.railcab.franchise.support.PostgresTestDatabase.CLOCK);
        importer = new LocationImportService(locationStore, audit, geometry);
    }

    private String id(LocationType type, String code) {
        return locationStore.findByKey(new LocationStore.Key("IN", type, code)).orElseThrow().id();
    }

    @Test
    void centresAreImportedWithThePlacesAndARepeatChangesNothing() {
        Result first = importer.importCsv(A, ADMIN, GOOD, false);

        assertThat(first.applied()).isTrue();
        assertThat(first.created()).isEqualTo(3);
        String vjw = id(LocationType.CITY, "VJW-AP");
        String ward = id(LocationType.WARD, "VJW-W12");
        assertThat(geometry.centroids(List.of(vjw, ward))).containsOnlyKeys(vjw)
                .containsEntry(vjw, new PlaceCentroid(16.5062, 80.648, 15_000));

        Result again = importer.importCsv(A, ADMIN, GOOD, false);
        assertThat(again.skipped()).isEqualTo(3);
        assertThat(again.updated()).isZero();
    }

    @Test
    void aNewCentreForAStoredPlaceIsAnUpdate() {
        importer.importCsv(A, ADMIN, GOOD, false);

        Result moved = importer.importCsv(A, ADMIN, HEADER + "IN,WARD,VJW-W12,Ward 12,,,,16.51,80.63,1500\n", false);

        assertThat(moved.updated()).isEqualTo(1);
        assertThat(geometry.centroids(List.of(id(LocationType.WARD, "VJW-W12"))).values()).containsExactly(new PlaceCentroid(16.51, 80.63, 1_500));
    }

    @Test
    void wrongCentresAreRowErrorsAndNothingIsWritten() {
        Result result = importer.importCsv(A, ADMIN, HEADER
                + "IN,STATE,AP,Andhra Pradesh,,,,15.9,,\n"
                + "IN,STATE,TS,Telangana,,,,,,500\n"
                + "IN,STATE,KA,Karnataka,,,,north,77.5,\n"
                + "IN,STATE,TN,Tamil Nadu,,,,95,78,\n"
                + "IN,STATE,KL,Kerala,,,,10,76,-3\n", false);

        assertThat(result.applied()).isFalse();
        assertThat(result.errors()).extracting(RowError::row).containsExactly(1, 2, 3, 4, 5);
        assertThat(result.errors()).extracting(RowError::field).containsExactly("longitude", "radius_m", "latitude", "latitude", "radius_m");
        assertThat(locationStore.findByKey(new LocationStore.Key("IN", LocationType.STATE, "KL"))).isEmpty();
    }

    @Test
    void withoutTheCentreStoreACentreIsRefusedButPlainRowsStillImport() {
        Result refused = importService.importCsv(A, ADMIN, HEADER + "IN,STATE,AP,Andhra Pradesh,,,,15.9,79.7,\n", false);
        assertThat(refused.errors()).singleElement().satisfies(e -> assertThat(e.message()).contains("not available"));

        assertThat(importService.importCsv(A, ADMIN, HEADER + "IN,STATE,AP,Andhra Pradesh,,,,,,\n", false).created()).isEqualTo(1);
    }
}
