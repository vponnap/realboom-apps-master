package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.LocationUseCase.Command;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationType;

/** The shared locations on a real PostgreSQL: parent rules, uniqueness, versions, deactivation, pickers and the audit trail. */
class LocationServiceOnPostgresTest extends LocationTestSupport {

    @Test
    void placesAreCreatedUnderTheirParentsWithTheirLevelAndPath() {
        Location state = place("STATE", "AP", "Andhra Pradesh", null);
        Location district = place("district", "AP-KR", "Krishna", state);
        Location town = place("TOWN", "NUZVID", "Nuzvid", district);

        assertThat(state.id()).isNotBlank();
        assertThat(state.version()).isZero();
        assertThat(state.active()).isTrue();
        assertThat(district.parent().code()).isEqualTo("AP");
        assertThat(town.level()).isEqualTo(LocationLevel.URBAN);
        assertThat(town.parent().name()).isEqualTo("Krishna");
        assertThat(locationService.get(town.id()).createdAt()).isEqualTo(com.railcab.franchise.support.PostgresTestDatabase.NOW);
        assertThat(audit.actions()).containsExactly("LOCATION_CREATED", "LOCATION_CREATED", "LOCATION_CREATED");
        assertThat(audit.last().tenantId()).isEqualTo(A);
        assertThat(audit.last().actorUserId()).isEqualTo(ADMIN);
        assertThat(audit.last().before()).isNull();
        assertThat(audit.last().after()).isEqualTo(town);
    }

    @Test
    void aWrongParentTypeAnotherCountryAnInactiveParentAndAnUnknownParentAreRefused() {
        Location state = place("STATE", "AP", "Andhra", null);
        Location village = place("VILLAGE", "V1", "Village", null);
        locationService.setActive(A, ADMIN, state.id(), false, null);

        assertThatThrownBy(() -> place("STATE", "X", "X", state)).hasMessageContaining("STATE cannot be under a STATE");
        assertThatThrownBy(() -> place("CITY", "C", "C", village)).hasMessageContaining("CITY cannot be under a VILLAGE");
        assertThatThrownBy(() -> locationService.create(A, ADMIN, new Command("US", "DISTRICT", "D", "D", state.id(), null, null, null)))
                .hasMessageContaining("same country");
        assertThatThrownBy(() -> place("DISTRICT", "D", "D", state)).hasMessageContaining("parent place is not active");
        assertThatThrownBy(() -> locationService.create(A, ADMIN, new Command("IN", "DISTRICT", "D", "D", "missing", null, null, null)))
                .hasMessageContaining("parent place does not exist");
        assertThat(locationService.create(A, ADMIN, new Command("IN", "DISTRICT", "D", "D", state.id(), false, null, null)).active()).isFalse();
    }

    @Test
    void theSameCountryTypeAndCodeIsAConflictButAnotherTypeMayReuseTheCode() {
        place("STATE", "AP", "Andhra", null);

        assertThatThrownBy(() -> place("STATE", "AP", "Other", null)).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThat(place("CITY", "AP", "A city coded AP", null).id()).isNotBlank();
        assertThat(locationService.create(A, ADMIN, new Command("US", "STATE", "AP", "Other country", null, null, null, null)).id()).isNotBlank();
    }

    @Test
    void anUpdateChangesNameCodeParentAndOrderAndNeedsTheVersionRead() {
        Location ap = place("STATE", "AP", "Andhra", null);
        Location ts = place("STATE", "TS", "Telangana", null);
        Location city = place("CITY", "HYD", "Hyderabad", ap);

        Location moved = locationService.update(A, ADMIN, city.id(), new Command(null, null, "HYD2", "Hyderabad City", ts.id(), null, 5, city.version()));

        assertThat(moved.parent().id()).isEqualTo(ts.id());
        assertThat(moved.code()).isEqualTo("HYD2");
        assertThat(moved.name()).isEqualTo("Hyderabad City");
        assertThat(moved.sortOrder()).isEqualTo(5);
        assertThat(moved.version()).isEqualTo(city.version() + 1);
        assertThat(moved.type()).isEqualTo(LocationType.CITY);
        assertThat(audit.last().action()).isEqualTo("LOCATION_UPDATED");
        assertThat(audit.last().before()).isEqualTo(city);
        assertThat(audit.last().after()).isEqualTo(moved);

        Location kept = locationService.update(A, ADMIN, city.id(), new Command(null, null, null, null, null, null, null, moved.version()));
        assertThat(kept.parent().id()).isEqualTo(ts.id());
        assertThat(kept.name()).isEqualTo("Hyderabad City");

        assertThatThrownBy(() -> locationService.update(A, ADMIN, city.id(), new Command(null, null, null, "x", null, null, null, null)))
                .hasMessageContaining("version is required");
        assertThatThrownBy(() -> locationService.update(A, ADMIN, city.id(), new Command(null, null, null, "x", null, null, null, city.version())))
                .isInstanceOf(FranchiseException.class).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThatThrownBy(() -> locationService.update(A, ADMIN, "missing", new Command(null, null, null, null, null, null, null, 0L)))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void anUpdateCannotBreakTheHierarchyOrTakeAnotherPlacesCode() {
        Location ap = place("STATE", "AP", "Andhra", null);
        Location district = place("DISTRICT", "D1", "D1", ap);
        Location other = place("DISTRICT", "D2", "D2", ap);

        assertThatThrownBy(() -> locationService.update(A, ADMIN, district.id(), new Command(null, null, null, null, district.id(), null, null, 0L)))
                .hasMessageContaining("DISTRICT cannot be under a DISTRICT");
        assertThatThrownBy(() -> locationService.update(A, ADMIN, ap.id(), new Command(null, null, null, null, district.id(), null, null, 0L)))
                .hasMessageContaining("STATE cannot be under a DISTRICT");
        assertThatThrownBy(() -> locationService.update(A, ADMIN, district.id(), new Command(null, null, "D2", null, null, null, null, 0L)))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThat(locationService.get(other.id()).code()).isEqualTo("D2");
    }

    @Test
    void movingUnderAnInactiveParentIsRefusedButStayingIsAllowed() {
        Location ap = place("STATE", "AP", "Andhra", null);
        Location ts = place("STATE", "TS", "Telangana", null);
        Location city = place("CITY", "C", "C", ap);
        locationService.setActive(A, ADMIN, ts.id(), false, null);

        assertThatThrownBy(() -> locationService.update(A, ADMIN, city.id(), new Command(null, null, null, null, ts.id(), null, null, 0L)))
                .hasMessageContaining("parent place is not active");
        assertThat(locationService.update(A, ADMIN, city.id(), new Command(null, null, null, "Renamed", ap.id(), null, null, 0L)).name())
                .isEqualTo("Renamed");
    }

    @Test
    void deactivatingHidesTheChildrenFromPickersAndReactivatingBringsThemBack() {
        Location state = place("STATE", "AP", "Andhra", null);
        Location district = place("DISTRICT", "D1", "Krishna", state);
        Location town = place("TOWN", "T1", "Nuzvid", district);
        Paging.Query page = new Paging.Query(0, 50);

        assertThat(locationService.children(state.id(), false, null, page).items()).extracting(Location::id).containsExactly(district.id());
        Location off = locationService.setActive(A, ADMIN, district.id(), false, null);
        assertThat(off.active()).isFalse();
        assertThat(audit.last().action()).isEqualTo("LOCATION_DEACTIVATED");

        assertThat(locationService.children(state.id(), false, null, page).items()).isEmpty();
        assertThat(locationService.children(district.id(), false, null, page).items()).isEmpty();
        assertThat(locationService.children(district.id(), true, null, page).items()).extracting(Location::id).containsExactly(town.id());
        assertThat(locationService.search(new LocationFilter("IN", null, null, null, null, true, null), page).items())
                .extracting(Location::id).containsExactly(state.id());
        assertThat(locationService.search(new LocationFilter("IN", null, null, null, false, false, null), page).items())
                .extracting(Location::id).containsExactly(district.id());
        assertThat(locationService.search(new LocationFilter("IN", null, null, null, null, true, "nuzvid"), page).items()).isEmpty();

        Location offVillage = locationService.create(A, ADMIN, new Command("IN", "VILLAGE", "V9", "V9", district.id(), false, null, null));
        assertThatThrownBy(() -> locationService.setActive(A, ADMIN, offVillage.id(), true, null)).hasMessageContaining("parent place is not active");
        assertThat(locationService.setActive(A, ADMIN, district.id(), true, null).active()).isTrue();
        assertThat(audit.last().action()).isEqualTo("LOCATION_ACTIVATED");
        assertThat(locationService.children(district.id(), false, null, page).items()).extracting(Location::id).containsExactly(town.id());
        int events = audit.changes.size();
        locationService.setActive(A, ADMIN, district.id(), true, null);
        assertThat(audit.changes).hasSize(events);
        assertThatThrownBy(() -> locationService.children("missing", false, null, page)).extracting(e -> ((FranchiseException) e).kind())
                .isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void aPlaceUsedByAnyOrganizationsPlansCannotBeDeactivatedAndTheAnswerNamesNobody() {
        Location state = place("STATE", "AP", "Andhra", null);
        Location city = place("CITY", "C", "C", state);
        Location unused = place("CITY", "U", "U", state);
        planAt(A, "MATRIMONY", city, 5);
        planAt(B, "RIDE", unused, 5);

        // A plan of ANOTHER organization blocks the change just the same, and the message is the same for both.
        assertThatThrownBy(() -> locationService.setActive(A, ADMIN, unused.id(), false, null)).isInstanceOf(FranchiseException.class)
                .hasMessage("The location is used by franchise plans and cannot be deactivated")
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThatThrownBy(() -> locationService.setActive(A, ADMIN, city.id(), false, null)).hasMessage("The location is used by franchise plans and cannot be deactivated");
        assertThatThrownBy(() -> locationService.update(A, ADMIN, city.id(),
                new Command(null, null, null, null, null, false, null, city.version()))).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(Kind.CONFLICT);
        assertThat(locationService.get(city.id()).active()).isTrue();
        // An unrelated place can be deactivated.
        assertThat(locationService.setActive(A, ADMIN, state.id(), true, null).active()).isTrue();
    }

    @Test
    void placesCarryNoOrganizationDataAndTheDeactivationRefusalLeaksNoneEither() throws Exception {
        Location state = place("STATE", "AP", "Andhra", null);
        Location city = place("CITY", "C", "C", state);
        uam.applications.add("SECRET_APP_A");
        planAt("org-secret-a", "SECRET_APP_A", city, 5);
        planAt("org-secret-a", "SECRET_APP_A", state, 5);

        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        String shown = json.writeValueAsString(locationService.search(LocationFilter.none(), new Paging.Query(0, 50)))
                + json.writeValueAsString(locationService.get(city.id())) + json.writeValueAsString(locationService.children(state.id(), true, null, new Paging.Query(0, 5)));
        assertThat(shown).doesNotContain("org-secret-a").doesNotContain("SECRET_APP_A").doesNotContain("agentLimit");
        FranchiseException refusal = org.junit.jupiter.api.Assertions.assertThrows(FranchiseException.class,
                () -> locationService.setActive("org-other", ADMIN, city.id(), false, null));
        assertThat(refusal.getMessage()).doesNotContain("org-secret-a").doesNotContain("SECRET_APP_A").doesNotContainPattern("\\d");
        // Both columns that could carry a tenant do not exist on the table.
        assertThat(db.jdbc().getJdbcTemplate().queryForList("select column_name from information_schema.columns where table_name = 'location'", String.class))
                .doesNotContain("tenant_id", "organization_id");
    }

    @Test
    void searchFiltersByCountryTypeLevelParentAndTextWithAStableCappedPage() {
        Location ap = place("STATE", "AP", "Andhra", null);
        Location ts = place("STATE", "TS", "Telangana", null);
        Location krishna = place("DISTRICT", "AP-KR", "Krishna", ap);
        place("CITY", "VZ", "Vizag 100%", ap);
        place("TOWN", "NZ", "Nuzvid", krishna);
        place("VILLAGE", "V1", "Small_village", krishna);
        locationService.create(A, ADMIN, new Command("US", "STATE", "TX", "Texas", null, null, null, null));
        Paging.Query all = new Paging.Query(0, 100);

        assertThat(locationService.search(new LocationFilter("IN", LocationType.STATE, null, null, null, false, null), all).items())
                .extracting(Location::code).containsExactly("AP", "TS");
        assertThat(locationService.search(new LocationFilter("US", null, null, null, null, false, null), all).items()).extracting(Location::code)
                .containsExactly("TX");
        assertThat(locationService.search(new LocationFilter(null, null, LocationLevel.URBAN, null, null, false, null), all).items())
                .extracting(Location::code).containsExactlyInAnyOrder("VZ", "NZ");
        assertThat(locationService.search(new LocationFilter(null, null, null, krishna.id(), null, false, null), all).items())
                .extracting(Location::code).containsExactlyInAnyOrder("NZ", "V1");
        assertThat(locationService.search(new LocationFilter(null, null, null, null, null, false, "100%"), all).items()).extracting(Location::code)
                .containsExactly("VZ");
        assertThat(locationService.search(new LocationFilter(null, null, null, null, null, false, "_village"), all).items()).extracting(Location::code)
                .containsExactly("V1");
        assertThat(locationService.search(new LocationFilter(null, null, null, null, null, false, "AP-kr"), all).items()).extracting(Location::code)
                .containsExactly("AP-KR");
        assertThat(ts.id()).isNotBlank();

        Paging.Result<Location> big = locationService.search(LocationFilter.none(), new Paging.Query(0, 5000));
        assertThat(big.size()).isEqualTo(Paging.MAX_SIZE);
        Paging.Result<Location> first = locationService.search(LocationFilter.none(), new Paging.Query(0, 3));
        Paging.Result<Location> second = locationService.search(LocationFilter.none(), new Paging.Query(1, 3));
        assertThat(first.totalElements()).isEqualTo(7);
        assertThat(first.items()).extracting(Location::id).doesNotContainAnyElementsOf(second.items().stream().map(Location::id).toList());
    }

    @Test
    void displayOrderComesBeforeName() {
        Location b = locationService.create(A, ADMIN, new Command("IN", "STATE", "B", "Zebra", null, null, 1, null));
        locationService.create(A, ADMIN, new Command("IN", "STATE", "A", "Apple", null, null, 2, null));
        locationService.create(A, ADMIN, new Command("IN", "STATE", "C", "Mango", null, null, 2, null));

        assertThat(locationService.search(LocationFilter.none(), new Paging.Query(0, 10)).items()).extracting(Location::code)
                .containsExactly("B", "A", "C");
        assertThat(b.sortOrder()).isEqualTo(1);
    }

    @Test
    void theStoreFindsPlacesByKeyAndWalksTheChain() {
        Location ap = place("STATE", "AP", "Andhra", null);
        Location district = place("DISTRICT", "D", "D", ap);
        Location mandal = place("MANDAL", "M", "M", district);
        Location village = place("VILLAGE", "V", "V", mandal);

        assertThat(locationStore.findByKey(new com.railcab.franchise.domain.location.LocationStore.Key("IN", LocationType.STATE, "AP"))).isPresent();
        assertThat(locationStore.findByKey(new com.railcab.franchise.domain.location.LocationStore.Key("IN", LocationType.STATE, "ZZ"))).isEmpty();
        assertThat(locationStore.chains(java.util.List.of(village.id(), ap.id()))).containsOnlyKeys(village.id(), ap.id());
        assertThat(locationStore.chains(java.util.List.of(village.id())).get(village.id())).extracting(Location::code)
                .containsExactly("V", "M", "D", "AP");
        assertThat(locationStore.chains(java.util.List.of())).isEmpty();
        assertThat(locationStore.chains(java.util.List.of("missing"))).isEmpty();
        assertThat(locationStore.usable(village.id())).isTrue();
        locationService.setActive(A, ADMIN, ap.id(), false, null);
        assertThat(locationStore.usable(village.id())).isFalse();
        assertThat(locationStore.usable("missing")).isFalse();
        assertThat(locationStore.find("missing")).isEmpty();
        assertThat(locationStore.inTransaction(() -> 7)).isEqualTo(7);
    }
}
