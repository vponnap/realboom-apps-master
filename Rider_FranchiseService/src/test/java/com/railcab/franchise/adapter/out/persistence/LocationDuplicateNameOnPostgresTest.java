package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.LocationImportUseCase.Result;
import com.railcab.franchise.application.LocationUseCase.Command;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationFilter;

/**
 * The duplicate check on places: the same type and name under the same parent is refused whatever the code, so one town is not listed
 * twice because it was imported under two code schemes. Everything else (another parent, another type, another country) stays allowed.
 */
class LocationDuplicateNameOnPostgresTest extends LocationTestSupport {

    private static final String HEADER = "country_code,type,code,name,parent_type,parent_code,active\n";

    private Result run(String csv, boolean dryRun) {
        return importService.importCsv(A, ADMIN, csv, dryRun);
    }

    private long count() {
        return locationService.search(LocationFilter.none(), new Paging.Query(0, 1)).totalElements();
    }

    @Test
    void aSecondPlaceWithTheSameTypeAndNameUnderTheSameParentIsRefusedWhateverItsCode() {
        Location punjab = place("STATE", "PB", "Punjab", null);
        place("DISTRICT", "PB-002", "Barnala", punjab);

        assertThatThrownBy(() -> place("DISTRICT", "PB-605", "Barnala", punjab))
                .isInstanceOf(FranchiseException.class)
                .hasMessageContaining("A district named \"Barnala\" already exists under Punjab (code PB-002)")
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThat(count()).isEqualTo(2);
    }

    @Test
    void theNameIsComparedWithoutCaseOrExtraSpaces() {
        Location punjab = place("STATE", "PB", "Punjab", null);
        place("DISTRICT", "PB-002", "Barnala", punjab);

        assertThatThrownBy(() -> place("DISTRICT", "PB-3", "  BARNALA ", punjab)).hasMessageContaining("already exists under Punjab");
    }

    @Test
    void theSameNameIsAllowedUnderAnotherParentOrForAnotherTypeOrInAnotherCountry() {
        Location punjab = place("STATE", "PB", "Punjab", null);
        Location assam = place("STATE", "AS", "Assam", null);
        place("DISTRICT", "PB-D", "Bastar", punjab);

        assertThat(place("DISTRICT", "AS-D", "Bastar", assam).id()).isNotBlank();
        assertThat(place("CITY", "PB-C", "Bastar", punjab).id()).isNotBlank();
        assertThat(locationService.create(A, ADMIN, new Command("US", "STATE", "PB", "Punjab", null, null, null, null)).id()).isNotBlank();
    }

    @Test
    void twoStatesWithTheSameNameAtTheTopOfTheCountryAreRefused() {
        place("STATE", "PB", "Punjab", null);

        assertThatThrownBy(() -> place("STATE", "PJ", "Punjab", null)).hasMessageContaining("A state named \"Punjab\" already exists in this country (code PB)");
    }

    @Test
    void renamingOrMovingAPlaceOntoAnExistingNameIsRefusedButKeepingItsOwnNameIsNot() {
        Location punjab = place("STATE", "PB", "Punjab", null);
        Location assam = place("STATE", "AS", "Assam", null);
        place("DISTRICT", "PB-1", "Barnala", punjab);
        Location other = place("DISTRICT", "PB-2", "Bathinda", punjab);
        Location inAssam = place("DISTRICT", "AS-1", "Barnala", assam);

        assertThatThrownBy(() -> locationService.update(A, ADMIN, other.id(), new Command(null, null, null, "barnala", null, null, null, other.version())))
                .hasMessageContaining("already exists under Punjab");
        assertThatThrownBy(() -> locationService.update(A, ADMIN, inAssam.id(), new Command(null, null, null, null, punjab.id(), null, null, inAssam.version())))
                .hasMessageContaining("already exists under Punjab");

        Location resaved = locationService.update(A, ADMIN, other.id(), new Command(null, null, null, "Bathinda", null, null, 7, other.version()));
        assertThat(resaved.sortOrder()).isEqualTo(7);
    }

    @Test
    void anImportRefusesARowThatRepeatsAStoredPlaceUnderADifferentCode() {
        run(HEADER + "IN,STATE,PB,Punjab,,,\nIN,DISTRICT,PB-002,Barnala,STATE,PB,\n", false);

        Result result = run(HEADER + "IN,DISTRICT,PB-605,Barnala,STATE,PB,\nIN,DISTRICT,PB-700,Moga,STATE,PB,\n", false);

        assertThat(result.applied()).isFalse();
        assertThat(result.errorCount()).isEqualTo(1);
        assertThat(result.errors().get(0).row()).isEqualTo(1);
        assertThat(result.errors().get(0).field()).isEqualTo("name");
        assertThat(result.errors().get(0).message()).contains("A district named \"Barnala\" already exists under Punjab (code PB-002)");
        assertThat(count()).isEqualTo(2);
    }

    @Test
    void anImportRefusesTwoRowsOfTheFileWithTheSameTypeNameAndParent() {
        Result result = run(HEADER + "IN,STATE,PB,Punjab,,,\nIN,DISTRICT,PB-1,Barnala,STATE,PB,\nIN,DISTRICT,PB-2,barnala,STATE,PB,\n", true);

        assertThat(result.errorCount()).isEqualTo(1);
        assertThat(result.errors().get(0).row()).isEqualTo(3);
        assertThat(result.errors().get(0).message()).contains("already in row 2");
    }

    @Test
    void runningTheSameFileAgainIsStillSafeAndCreatesNothingNew() {
        String file = HEADER + "IN,STATE,PB,Punjab,,,\nIN,DISTRICT,PB-002,Barnala,STATE,PB,\n";
        run(file, false);

        Result again = run(file, false);

        assertThat(again.errorCount()).isZero();
        assertThat(again.created()).isZero();
        assertThat(again.skipped()).isEqualTo(2);
        assertThat(count()).isEqualTo(2);
    }

    @Test
    void aStoredPairThatAlreadyRepeatsIsLeftAloneByAReimportThatChangesNothingAboutThem() {
        Location punjab = place("STATE", "PB", "Punjab", null);
        place("DISTRICT", "PB-002", "Barnala", punjab);
        // Stored before the check existed: the same district under a second code scheme.
        db.jdbc().update("insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at) "
                + "values ('legacy', 'IN', 'DISTRICT', 'PB-605', 'Barnala', :parent, true, 0, 0, now(), now())",
                new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("parent", punjab.id()));

        Result result = run(HEADER + "IN,DISTRICT,PB-605,Barnala,STATE,PB,\n", false);

        assertThat(result.errorCount()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
    }
}
