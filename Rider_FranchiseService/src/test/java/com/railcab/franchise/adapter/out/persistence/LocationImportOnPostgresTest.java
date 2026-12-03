package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.LocationImportUseCase.Result;
import com.railcab.franchise.application.LocationImportUseCase.RowError;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationCsvParser;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationType;

/** The CSV import on a real PostgreSQL: validate first, dry run, per-row errors, upsert, idempotency, atomicity and the caps. */
class LocationImportOnPostgresTest extends LocationTestSupport {

    private static final String HEADER = "country_code,type,code,name,parent_type,parent_code,active\n";

    private static final String GOOD = HEADER
            + "IN,CITY,VZG,Visakhapatnam,DISTRICT,AP-VSP,\n"
            + "IN,DISTRICT,AP-VSP,Visakhapatnam,STATE,AP,\n"
            + "IN,STATE,AP,Andhra Pradesh,,,\n"
            + "IN,WARD,W1,Ward 1,CITY,VZG,true\n";

    private Result run(String csv, boolean dryRun) {
        return importService.importCsv(A, ADMIN, csv, dryRun);
    }

    private long count() {
        return locationService.search(LocationFilter.none(), new Paging.Query(0, 1)).totalElements();
    }

    @Test
    void aDryRunReportsWhatWouldHappenAndWritesNothing() {
        Result result = run(GOOD, true);

        assertThat(result.dryRun()).isTrue();
        assertThat(result.applied()).isFalse();
        assertThat(result.totalRows()).isEqualTo(4);
        assertThat(result.created()).isEqualTo(4);
        assertThat(result.updated()).isZero();
        assertThat(result.errorCount()).isZero();
        assertThat(count()).isZero();
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void anImportCreatesParentsBeforeChildrenWhateverTheOrderOfTheFileAndAuditsOnce() {
        Result result = run(GOOD, false);

        assertThat(result.applied()).isTrue();
        assertThat(result.created()).isEqualTo(4);
        Location ward = locationStore.findByKey(new LocationStore.Key("IN", LocationType.WARD, "W1")).orElseThrow();
        assertThat(ward.parent().code()).isEqualTo("VZG");
        assertThat(locationStore.chains(List.of(ward.id())).get(ward.id())).extracting(Location::code).containsExactly("W1", "VZG", "AP-VSP", "AP");
        assertThat(audit.actions()).containsExactly("LOCATION_IMPORTED");
        assertThat(audit.last().after()).isEqualTo(java.util.Map.of("rows", 4, "created", 4, "updated", 0, "skipped", 0));
        assertThat(audit.last().tenantId()).isEqualTo(A);
    }

    @Test
    void runningTheSameFileAgainChangesNothing() {
        run(GOOD, false);
        List<Location> before = locationService.search(LocationFilter.none(), new Paging.Query(0, 50)).items();

        Result again = run(GOOD, false);

        assertThat(again.applied()).isTrue();
        assertThat(again.created()).isZero();
        assertThat(again.updated()).isZero();
        assertThat(again.skipped()).isEqualTo(4);
        assertThat(locationService.search(LocationFilter.none(), new Paging.Query(0, 50)).items()).isEqualTo(before);
    }

    @Test
    void anExistingPlaceIsUpdatedByCountryTypeAndCodeAndABlankParentOrActiveLeavesItAlone() {
        run(GOOD, false);

        Result result = run(HEADER + "IN,CITY,VZG,Vizag,,,false\nIN,STATE,AP,Andhra Pradesh,,,\n", false);

        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        Location city = locationStore.findByKey(new LocationStore.Key("IN", LocationType.CITY, "VZG")).orElseThrow();
        assertThat(city.name()).isEqualTo("Vizag");
        assertThat(city.active()).isFalse();
        assertThat(city.parent().code()).isEqualTo("AP-VSP");
        assertThat(city.version()).isEqualTo(1);

        Result keepActive = run(HEADER + "IN,CITY,VZG,Vizag,,,\n", false);
        assertThat(keepActive.skipped()).isEqualTo(1);
        assertThat(locationStore.findByKey(new LocationStore.Key("IN", LocationType.CITY, "VZG")).orElseThrow().active()).isFalse();
    }

    @Test
    void aNewParentOfAnExistingPlaceIsApplied() {
        run(GOOD, false);

        Result result = run(HEADER + "IN,STATE,TS,Telangana,,,\nIN,DISTRICT,AP-VSP,Visakhapatnam,STATE,TS,\n", false);

        assertThat(result.created()).isEqualTo(1);
        assertThat(result.updated()).isEqualTo(1);
        assertThat(locationStore.findByKey(new LocationStore.Key("IN", LocationType.DISTRICT, "AP-VSP")).orElseThrow().parent().code()).isEqualTo("TS");
    }

    @Test
    void aBigFileCanBeLoadedInSeveralImportsBecauseParentsAreFoundByTypeAndCode() {
        run(HEADER + "IN,STATE,AP,Andhra,,,\n", false);
        run(HEADER + "IN,DISTRICT,AP-KR,Krishna,STATE,AP,\n", false);

        Result result = run(HEADER + "IN,TOWN,NZ,Nuzvid,DISTRICT,AP-KR,\n", false);

        assertThat(result.applied()).isTrue();
        assertThat(locationStore.findByKey(new LocationStore.Key("IN", LocationType.TOWN, "NZ")).orElseThrow().parent().name()).isEqualTo("Krishna");
    }

    @Test
    void everyRowIsCheckedAndEachProblemIsReportedWithItsRowLineAndColumn() {
        run(HEADER + "IN,STATE,AP,Andhra,,,\nIN,STATE,OFF,Off state,,,false\nIN,CITY,USED,Used city,STATE,AP,\n", false);
        planAt(A, "MATRIMONY", locationStore.findByKey(new LocationStore.Key("IN", LocationType.CITY, "USED")).orElseThrow(), 3);
        String csv = HEADER
                + "IN,STATE,OK,Fine,,,\n"                                  // 1 ok
                + "INDIA,STATE,B1,Bad country,,,\n"                         // 2
                + "IN,PLANET,B2,Bad type,,,\n"                              // 3
                + "IN,CITY,,No code,,,\n"                                   // 4
                + "IN,CITY,B4,,,,\n"                                        // 5
                + "IN,CITY,B5,Half parent,STATE,,\n"                        // 6
                + "IN,CITY,B6,Lost parent,STATE,NOPE,\n"                    // 7
                + "IN,STATE,B7,State under state,STATE,AP,\n"               // 8
                + "IN,CITY,B8,Bad active,STATE,AP,maybe\n"                  // 9
                + "IN,STATE,OK,Same key again,,,\n"                         // 10
                + "IN,CITY,B9,Under inactive,STATE,OFF,\n"                  // 11
                + "IN,CITY,USED,Used city,STATE,AP,false\n"                 // 12
                + "IN,VILLAGE,B10,Village under city in file,CITY,B6,\n";   // 13
        long before = count();
        int auditedBefore = audit.changes.size();

        Result result = run(csv, false);

        assertThat(result.applied()).isFalse();
        assertThat(result.totalRows()).isEqualTo(13);
        assertThat(result.errorsTruncated()).isFalse();
        assertThat(result.errors()).extracting(RowError::row).containsExactly(2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        assertThat(error(result, 2).field()).isEqualTo("country_code");
        assertThat(error(result, 3).field()).isEqualTo("type");
        assertThat(error(result, 4)).extracting(RowError::field, RowError::message).containsExactly("code", "The code is required");
        assertThat(error(result, 5).field()).isEqualTo("name");
        assertThat(error(result, 6)).extracting(RowError::field).isEqualTo("parent_code");
        assertThat(error(result, 7).message()).contains("not in the file and not in the reference");
        assertThat(error(result, 8).message()).contains("STATE cannot be under a STATE");
        assertThat(error(result, 9)).extracting(RowError::field).isEqualTo("active");
        assertThat(error(result, 10).message()).contains("already in row 1");
        assertThat(error(result, 11).message()).contains("parent is not active");
        assertThat(error(result, 12)).extracting(RowError::field, RowError::message).containsExactly("active", LocationConstants.IN_USE_MESSAGE);
        assertThat(error(result, 12).line()).isEqualTo(13);
        // Nothing was written, not even the good rows.
        assertThat(count()).isEqualTo(before);
        assertThat(audit.changes).hasSize(auditedBefore);
    }

    private static RowError error(Result result, int row) {
        return result.errors().stream().filter(e -> e.row() == row).findFirst().orElseThrow();
    }

    @Test
    void aDryRunOfAWrongFileReportsTheErrorsToo() {
        Result result = run(HEADER + "IN,CITY,A,,,,\nIN,CITY,B,Fine,,,\n", true);

        assertThat(result.errorCount()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.applied()).isFalse();
    }

    @Test
    void anInactiveParentInTheFileMakesAnActiveChildAnError() {
        Result result = run(HEADER + "IN,STATE,AP,Andhra,,,false\nIN,DISTRICT,D,D,STATE,AP,true\nIN,DISTRICT,D2,D2,STATE,AP,false\n", true);

        assertThat(result.errors()).extracting(RowError::row).containsExactly(2);
    }

    @Test
    void aFailureDuringTheWriteRollsEverythingBack() {
        run(HEADER + "IN,STATE,AP,Andhra,,,\n", false);
        long before = count();
        // A name that passes the checks but not the column (Postgres counts characters, the rule allows 200; a code collision is simpler):
        // the same key under a different type is fine, so force a database failure through a stale version instead.
        Location ap = locationStore.findByKey(new LocationStore.Key("IN", LocationType.STATE, "AP")).orElseThrow();
        LocationStore failing = new LocationStore() {
            public java.util.Optional<Location> find(String id) { return locationStore.find(id); }
            public java.util.Optional<Location> findByKey(Key key) { return locationStore.findByKey(key); }
            public java.util.Map<Key, Location> findByKeys(java.util.Collection<Key> keys) { return locationStore.findByKeys(keys); }
            public java.util.Optional<Location> findSameName(String country, LocationType type, String parentId, String name, String excludeId) { return locationStore.findSameName(country, type, parentId, name, excludeId); }
            public Paging.Result<Location> search(LocationFilter filter, Paging.Query page) { return locationStore.search(filter, page); }
            public Location insert(Location location) { return locationStore.insert(location); }
            public Location update(Location location, long expectedVersion) { return locationStore.update(location, expectedVersion + 99); }
            public java.util.Map<String, List<Location>> chains(java.util.Collection<String> ids) { return locationStore.chains(ids); }
            public boolean usedByPlans(String id) { return locationStore.usedByPlans(id); }
            public boolean usable(String id) { return locationStore.usable(id); }
            public <T> T inTransaction(java.util.function.Supplier<T> work) { return locationStore.inTransaction(work); }
        };
        var importer = new com.railcab.franchise.application.LocationImportService(failing, audit);

        assertThatThrownBy(() -> importer.importCsv(A, ADMIN, HEADER + "IN,STATE,NEW,New state,,,\nIN,DISTRICT,D,D,STATE,NEW,\nIN,STATE,AP,Renamed,,,\n", false))
                .hasMessageContaining("changed by someone else");

        assertThat(count()).isEqualTo(before);
        assertThat(locationStore.findByKey(new LocationStore.Key("IN", LocationType.STATE, "NEW"))).isEmpty();
        assertThat(locationStore.find(ap.id()).orElseThrow().name()).isEqualTo("Andhra");
    }

    @Test
    void jsonRowsAreImportedLikeCsvRows() {
        List<LocationCsvParser.Row> rows = new ArrayList<>();
        rows.add(new LocationCsvParser.Row(1, 1, "IN", "STATE", "TS", "Telangana", "", "", ""));
        rows.add(new LocationCsvParser.Row(2, 2, "in", "city", "HYD", "Hyderabad", "state", "TS", "yes"));

        Result result = importService.importRows(A, ADMIN, rows, false);

        assertThat(result.created()).isEqualTo(2);
        assertThat(locationStore.findByKey(new LocationStore.Key("IN", LocationType.CITY, "HYD")).orElseThrow().active()).isTrue();
    }

    @Test
    void noRowsTooManyRowsAndAnUnreadableFileAreRefusedOutright() {
        assertThatThrownBy(() -> importService.importRows(A, ADMIN, List.of(), false)).hasMessageContaining("no rows");
        assertThatThrownBy(() -> importService.importRows(A, ADMIN, null, false)).hasMessageContaining("no rows");
        List<LocationCsvParser.Row> many = new ArrayList<>();
        for (int i = 0; i <= LocationConstants.IMPORT_MAX_ROWS; i++) {
            many.add(new LocationCsvParser.Row(i + 1, i + 1, "IN", "CITY", "C" + i, "N", "", "", ""));
        }
        assertThatThrownBy(() -> importService.importRows(A, ADMIN, many, true)).hasMessageContaining("Too many rows");
        assertThatThrownBy(() -> run("code,name\nA,B\n", false)).hasMessageContaining("missing the column");
    }

    @Test
    void theErrorListIsCappedButTheCountIsNot() {
        StringBuilder csv = new StringBuilder(HEADER);
        for (int i = 0; i < LocationConstants.IMPORT_MAX_ERRORS_LISTED + 25; i++) {
            csv.append("IN,CITY,C").append(i).append(",,,,\n");
        }

        Result result = run(csv.toString(), true);

        assertThat(result.errorCount()).isEqualTo(LocationConstants.IMPORT_MAX_ERRORS_LISTED + 25);
        assertThat(result.errors()).hasSize(LocationConstants.IMPORT_MAX_ERRORS_LISTED);
        assertThat(result.errorsTruncated()).isTrue();
    }

    @Test
    void aFullSizeImportIsAppliedInOneTransaction() {
        StringBuilder csv = new StringBuilder(HEADER).append("IN,STATE,AP,Andhra,,,\n");
        for (int i = 1; i < LocationConstants.IMPORT_MAX_ROWS; i++) {
            csv.append("IN,VILLAGE,V").append(i).append(",Village ").append(i).append(",STATE,AP,\n");
        }
        // Villages cannot sit directly under a state: the whole file is refused and the state is not created.
        Result refused = run(csv.toString(), false);
        assertThat(refused.applied()).isFalse();
        assertThat(count()).isZero();

        StringBuilder good = new StringBuilder(HEADER).append("IN,STATE,AP,Andhra,,,\nIN,DISTRICT,AP-D,D,STATE,AP,\n");
        for (int i = 2; i < LocationConstants.IMPORT_MAX_ROWS; i++) {
            good.append("IN,VILLAGE,V").append(i).append(",Village ").append(i).append(",DISTRICT,AP-D,\n");
        }
        Result applied = run(good.toString(), false);
        assertThat(applied.applied()).isTrue();
        assertThat(applied.created()).isEqualTo(LocationConstants.IMPORT_MAX_ROWS);
        assertThat(count()).isEqualTo(LocationConstants.IMPORT_MAX_ROWS);
        assertThat(run(good.toString(), false).skipped()).isEqualTo(LocationConstants.IMPORT_MAX_ROWS);
    }
}
