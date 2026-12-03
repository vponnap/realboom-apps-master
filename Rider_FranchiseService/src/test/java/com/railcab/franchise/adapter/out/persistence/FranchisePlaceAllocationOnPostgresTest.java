package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.PlaceHold;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * Allocating a place to a franchise on a real PostgreSQL: one ACTIVE franchise per organization may cover a place for an
 * application, a closed or suspended one releases it, other organizations and other applications are unaffected, and two
 * parallel claims of one place cannot both win.
 */
class FranchisePlaceAllocationOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String ADMIN = "admin-1";
    private static final String MATRI = "MATRIMONY";
    private static final String RIDE = "RIDE";

    private PostgresTestDatabase db;
    private JdbcFranchiseStore store;
    private JdbcLocationStore locations;
    private FranchiseService service;
    private Location state;
    private Location district;
    private Location town;
    private Location otherTown;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        FakeUamAccess uam = new FakeUamAccess();
        FranchiseNotifier quiet = new FranchiseNotifier() {
            @Override
            public void welcome(FranchiseWelcome welcome) {
            }

            @Override
            public boolean moreAgentsRequested(MoreAgentsRequest request) {
                return true;
            }
        };
        service = new FranchiseService(store, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), quiet, new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, locations);
        state = place(LocationType.STATE, "AP", "Andhra Pradesh", null);
        district = place(LocationType.DISTRICT, "AP-KR", "Krishna", state);
        town = place(LocationType.TOWN, "NZ-AP-KR", "Nuzvid", district);
        otherTown = place(LocationType.TOWN, "GV-AP-KR", "Gudivada", district);
    }

    private Location place(LocationType type, String code, String name, Location parent) {
        return locations.insert(new Location(null, "IN", type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0, null, null));
    }

    private static ApplicationTerms at(String app, Location where) {
        return new ApplicationTerms(app, 5, new BigDecimal("100000")).withLocation(where == null ? null : where.id());
    }

    private FranchiseView open(String tenant, String ownerEmail, ApplicationTerms... terms) {
        return service.create(tenant, ADMIN, new CreateFranchiseCommand(List.of(terms), null, ownerEmail, "Owner " + ownerEmail, "9999"));
    }

    private FranchiseException refused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        Throwable thrown = org.assertj.core.api.Assertions.catchThrowable(call);
        assertThat(thrown).isInstanceOf(FranchiseException.class);
        return (FranchiseException) thrown;
    }

    private void setStatus(String franchiseId, String status) {
        db.jdbc().getJdbcTemplate().update("update franchise set status = ? where id = ?", status, franchiseId);
    }

    @Test
    void aFranchiseOpenedForAPlaceCarriesItAndShowsItsName() {
        FranchiseView franchise = open(A, "o@x.co", at(MATRI, town));

        ApplicationView application = franchise.application(MATRI).orElseThrow();
        assertThat(application.locationId()).isEqualTo(town.id());
        assertThat(application.locationName()).isEqualTo("Nuzvid");
        assertThat(store.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().locationId()).isEqualTo(town.id());
    }

    @Test
    void aFranchiseWithNoPlaceStillWorks() {
        FranchiseView franchise = open(A, "o@x.co", at(MATRI, null));

        assertThat(franchise.application(MATRI).orElseThrow().locationId()).isNull();
        assertThat(franchise.application(MATRI).orElseThrow().locationName()).isNull();
    }

    @Test
    void aPlaceHeldByAnActiveFranchiseCannotBeGivenToAnotherForTheSameApplication() {
        FranchiseView first = open(A, "first@x.co", at(MATRI, town));

        FranchiseException refusal = refused(() -> open(A, "second@x.co", at(MATRI, town)));

        assertThat(refusal.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        assertThat(refusal.getMessage()).contains(first.code()).contains("MATRIMONY").contains("closed or inactive");
        // Nothing was made for the refused one: no second franchise.
        assertThat(store.list(A, null)).extracting(FranchiseView::unitId).containsExactly(first.unitId());
    }

    @Test
    void aRefusedOpeningLeavesNothingBehindEvenWhenOnlyTheSecondApplicationClashes() {
        open(A, "first@x.co", at(RIDE, town));

        refused(() -> open(A, "second@x.co", at(MATRI, otherTown), at(RIDE, town)));

        assertThat(store.list(A, null)).hasSize(1);
        assertThat(store.holderOfPlaceForUpdate(A, MATRI, otherTown.id())).isEmpty();
    }

    @Test
    void theSamePlaceCanBeUsedForAnotherApplicationAndAnotherPlaceForTheSameApplication() {
        open(A, "first@x.co", at(MATRI, town));

        FranchiseView otherApplication = open(A, "ride@x.co", at(RIDE, town));
        FranchiseView otherPlace = open(A, "gv@x.co", at(MATRI, otherTown));

        assertThat(otherApplication.application(RIDE).orElseThrow().locationId()).isEqualTo(town.id());
        assertThat(otherPlace.application(MATRI).orElseThrow().locationId()).isEqualTo(otherTown.id());
    }

    @Test
    void anotherOrganizationMayCoverTheSamePlaceAndNeverLearnsWhoHoldsItInThisOne() {
        open(A, "first@x.co", at(MATRI, town));

        FranchiseView inOtherOrganization = open(B, "b@x.co", at(MATRI, town));

        assertThat(inOtherOrganization.application(MATRI).orElseThrow().locationId()).isEqualTo(town.id());
        assertThat(store.holderOfPlaceForUpdate(B, MATRI, town.id())).contains(inOtherOrganization.code());
        assertThat(store.list(B, null)).hasSize(1);
    }

    @Test
    void aDistrictCannotBeClaimedWhileItsStateIsHeld() {
        FranchiseView stateHolder = open(A, "state@x.co", at(MATRI, state));

        FranchiseException refusal = refused(() -> open(A, "district@x.co", at(MATRI, district)));

        assertThat(refusal.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        assertThat(refusal.getMessage()).contains("inside Andhra Pradesh").contains(stateHolder.code()).contains("MATRIMONY");
        assertThat(store.list(A, null)).extracting(FranchiseView::unitId).containsExactly(stateHolder.unitId());
    }

    @Test
    void aTownCannotBeClaimedWhileAnyPlaceAboveItIsHeld() {
        FranchiseView districtHolder = open(A, "district@x.co", at(MATRI, district));
        FranchiseException refusal = refused(() -> open(A, "town@x.co", at(MATRI, town)));
        assertThat(refusal.getMessage()).contains("inside Krishna").contains(districtHolder.code());
    }

    @Test
    void aStateCannotBeClaimedWhileADistrictOrTownInsideItIsHeld() {
        FranchiseView districtHolder = open(A, "district@x.co", at(MATRI, district));
        FranchiseException overDistrict = refused(() -> open(A, "state@x.co", at(MATRI, state)));
        assertThat(overDistrict.getMessage()).contains("Krishna").contains("lies inside this place").contains(districtHolder.code());
        setStatus(districtHolder.unitId(), "CLOSED");
        open(A, "town@x.co", at(MATRI, town));
        FranchiseException overTown = refused(() -> open(A, "state2@x.co", at(MATRI, state)));
        assertThat(overTown.getMessage()).contains("Nuzvid").contains("lies inside this place");
    }

    @Test
    void siblingsUnderOneParentAreNotInConflictAndAnotherApplicationOrOrganizationIsUnaffected() {
        open(A, "town@x.co", at(MATRI, town));
        assertThat(open(A, "sibling@x.co", at(MATRI, otherTown)).application(MATRI)).isPresent();
        assertThat(open(A, "ride@x.co", at(RIDE, state)).application(RIDE)).isPresent();
        assertThat(open(B, "other-org@x.co", at(MATRI, state)).application(MATRI)).isPresent();
    }

    @Test
    void aClosedOrSuspendedFranchiseReleasesTheStateAndTheDistrictsInsideIt() {
        FranchiseView stateHolder = open(A, "state@x.co", at(MATRI, state));
        setStatus(stateHolder.unitId(), "SUSPENDED");
        FranchiseView districtHolder = open(A, "district@x.co", at(MATRI, district));
        assertThat(districtHolder.application(MATRI).orElseThrow().locationId()).isEqualTo(district.id());
        setStatus(districtHolder.unitId(), "CLOSED");
        setStatus(stateHolder.unitId(), "ACTIVE");
        refused(() -> open(A, "town@x.co", at(MATRI, town)));
    }

    @Test
    void theOverlapLookupReportsTheSamePlaceBeforeAnAncestorBeforeADescendantAndIgnoresTheAskingFranchise() {
        FranchiseView districtHolder = open(A, "district@x.co", at(MATRI, district));
        PlaceHold above = store.overlappingHolderForUpdate(A, MATRI, state.id(), null).orElseThrow();
        assertThat(above.relation()).isEqualTo(PlaceHold.Relation.INSIDE_CLAIMED);
        assertThat(above.franchiseCode()).isEqualTo(districtHolder.code());
        assertThat(above.placeName()).isEqualTo("Krishna");
        PlaceHold below = store.overlappingHolderForUpdate(A, MATRI, town.id(), null).orElseThrow();
        assertThat(below.relation()).isEqualTo(PlaceHold.Relation.CONTAINS_CLAIMED);
        PlaceHold same = store.overlappingHolderForUpdate(A, MATRI, district.id(), null).orElseThrow();
        assertThat(same.relation()).isEqualTo(PlaceHold.Relation.SAME);
        assertThat(store.overlappingHolderForUpdate(A, MATRI, district.id(), districtHolder.code())).isEmpty();
        assertThat(store.overlappingHolderForUpdate(A, MATRI, otherTown.id(), districtHolder.code())).isEmpty();
        assertThat(store.overlappingHolderForUpdate(A, RIDE, state.id(), null)).isEmpty();
    }

    @Test
    void aClosedOrSuspendedFranchiseReleasesItsPlace() {
        FranchiseView first = open(A, "first@x.co", at(MATRI, town));
        setStatus(first.unitId(), "SUSPENDED");
        FranchiseView second = open(A, "second@x.co", at(MATRI, town));
        assertThat(second.application(MATRI).orElseThrow().locationId()).isEqualTo(town.id());

        setStatus(second.unitId(), "CLOSED");
        FranchiseView third = open(A, "third@x.co", at(MATRI, town));

        assertThat(third.application(MATRI).orElseThrow().locationId()).isEqualTo(town.id());
        assertThat(store.holderOfPlaceForUpdate(A, MATRI, town.id())).contains(third.code());
    }

    @Test
    void aPlaceThatDoesNotExistOrIsInactiveOrSitsUnderAnInactivePlaceIsRefused() {
        refused(() -> open(A, "x@x.co", at(MATRI, null).withLocation("no-such-place")));

        locations.update(new Location(town.id(), "IN", town.type(), town.code(), town.name(), town.parent(), false, 0, 0, null, null), town.version());
        assertThat(refused(() -> open(A, "y@x.co", at(MATRI, town))).getMessage()).contains("inactive");

        Location current = locations.find(district.id()).orElseThrow();
        locations.update(new Location(current.id(), "IN", current.type(), current.code(), current.name(), current.parent(), false, 0, 0, null, null),
                current.version());
        assertThat(refused(() -> open(A, "z@x.co", at(MATRI, otherTown))).getMessage()).contains("inactive");
        assertThat(store.list(A, null)).isEmpty();
    }

    @Test
    void anApplicationAddedLaterIsCheckedTheSameWay() {
        FranchiseView holder = open(A, "first@x.co", at(RIDE, town));
        FranchiseView other = open(A, "other@x.co", at(MATRI, otherTown));

        FranchiseException refusal = refused(() -> service.addApplication(A, ADMIN, other.unitId(), at(RIDE, town)));
        assertThat(refusal.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        assertThat(refusal.getMessage()).contains(holder.code());
        assertThat(store.find(A, other.unitId()).orElseThrow().application(RIDE)).isEmpty();

        FranchiseView withRide = service.addApplication(A, ADMIN, other.unitId(), at(RIDE, otherTown));
        assertThat(withRide.application(RIDE).orElseThrow().locationId()).isEqualTo(otherTown.id());
    }

    @Test
    void thePlaceOfAnExistingFranchiseCanBeSetOrMovedButNotOntoAnotherActiveFranchisesPlace() {
        FranchiseView holder = open(A, "first@x.co", at(MATRI, town));
        FranchiseView none = open(A, "none@x.co", at(MATRI, null));

        FranchiseException refusal = refused(() -> service.updateApplication(A, none.unitId(), at(MATRI, town)));
        assertThat(refusal.getMessage()).contains(holder.code());

        FranchiseView moved = service.updateApplication(A, none.unitId(), at(MATRI, otherTown));
        assertThat(moved.application(MATRI).orElseThrow().locationId()).isEqualTo(otherTown.id());

        // Its own place is not a clash with itself, and a change that names no place leaves the place alone.
        FranchiseView same = service.updateApplication(A, none.unitId(), at(MATRI, otherTown));
        assertThat(same.application(MATRI).orElseThrow().locationId()).isEqualTo(otherTown.id());
        FranchiseView untouched = service.updateApplication(A, none.unitId(), new ApplicationTerms(MATRI, 7, new BigDecimal("5")));
        assertThat(untouched.application(MATRI).orElseThrow().locationId()).isEqualTo(otherTown.id());
        assertThat(untouched.application(MATRI).orElseThrow().agentLimit()).isEqualTo(7);
    }

    @Test
    void aServiceWithoutPlacesRefusesAPlaceInsteadOfIgnoringIt() {
        FranchiseService withoutPlaces = new FranchiseService(store, new FakeUamAccess(),
                new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), db.transaction(), new FranchiseNotifier() {
                    @Override
                    public void welcome(FranchiseWelcome welcome) {
                    }

                    @Override
                    public boolean moreAgentsRequested(MoreAgentsRequest request) {
                        return true;
                    }
                }, new io.micrometer.core.instrument.simple.SimpleMeterRegistry());

        assertThatThrownBy(() -> withoutPlaces.create(A, ADMIN, new CreateFranchiseCommand(List.of(at(MATRI, town)), null, "o@x.co", "O", "9")))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("Places are not available");
    }

    @Test
    void twoParallelOpeningsOfOnePlaceLeaveExactlyOneWinner() throws Exception {
        int callers = 6;
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < callers; i++) {
            String email = "race" + i + "@x.co";
            results.add(pool.submit(() -> {
                go.await();
                try {
                    open(A, email, at(MATRI, town));
                    return true;
                } catch (FranchiseException e) {
                    return false;
                }
            }));
        }
        go.countDown();
        int winners = 0;
        for (Future<Boolean> result : results) {
            try {
                winners += result.get() ? 1 : 0;
            } catch (ExecutionException e) {
                throw new AssertionError(e.getCause());
            }
        }
        pool.shutdownNow();

        assertThat(winners).isEqualTo(1);
        assertThat(store.list(A, null).stream().filter(f -> town.id().equals(f.application(MATRI).orElseThrow().locationId()))).hasSize(1);
    }
}
