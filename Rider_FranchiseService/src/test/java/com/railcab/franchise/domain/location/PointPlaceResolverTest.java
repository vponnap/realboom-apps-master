package com.railcab.franchise.domain.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.PlaceGeometryStore.PlaceCandidate;

/** The centre-and-radius walk: deepest matching place, nearest centre (relative to radius) between overlapping siblings. */
class PointPlaceResolverTest {

    private static Location place(String id, LocationType type, boolean active) {
        return new Location(id, "IN", type, id, id, null, active, 0, 0, null, null);
    }

    private static List<Location> chain(Location... places) {
        return new ArrayList<>(List.of(places));
    }

    private final Location state = place("st", LocationType.STATE, true);
    private final Location city = place("city", LocationType.CITY, true);
    private final Location wardA = place("wa", LocationType.WARD, true);
    private final Location wardB = place("wb", LocationType.WARD, true);

    private final Map<String, List<Location>> chains = Map.of(
            "st", chain(state), "city", chain(city, state), "wa", chain(wardA, city, state), "wb", chain(wardB, city, state));

    @Test
    void overlappingWardsAreSettledByTheNearestCentreRelativeToItsRadius() {
        List<PlaceCandidate> candidates = List.of(
                new PlaceCandidate("city", LocationType.CITY, new PlaceCentroid(17.0, 78.0, 20_000)),
                new PlaceCandidate("wa", LocationType.WARD, new PlaceCentroid(17.001, 78.0, 2_000)),
                new PlaceCandidate("wb", LocationType.WARD, new PlaceCentroid(17.010, 78.0, 2_000)));

        // About 330 m from ward A's centre and 670 m from ward B's: both circles hold the point, A is nearer.
        assertThat(PointPlaceResolver.resolve(17.004, 78.0, candidates, chains, "city")).map(LocatedPlace::locationId).contains("wa");
        assertThat(PointPlaceResolver.resolve(17.009, 78.0, candidates, chains, "city")).map(LocatedPlace::locationId).contains("wb");
    }

    @Test
    void theDefaultRadiusOfTheTypeAppliesWhenAPlaceHasNone() {
        List<PlaceCandidate> candidates = List.of(new PlaceCandidate("wa", LocationType.WARD, new PlaceCentroid(17.0, 78.0, null)));

        // A ward's default radius is 2 km: 1.1 km away is in, 3.3 km away is out.
        assertThat(PointPlaceResolver.resolve(17.01, 78.0, candidates, chains, null)).map(LocatedPlace::locationId).contains("wa");
        assertThat(PointPlaceResolver.resolve(17.03, 78.0, candidates, chains, null)).isEmpty();
        assertThat(PlaceGeometry.defaultRadius(LocationType.WARD)).isEqualTo(2_000);
    }

    @Test
    void theAnchorIsTheAnswerWhenNothingBelowItMatchesAndAnInactiveAnchorGivesNothing() {
        assertThat(PointPlaceResolver.resolve(17.0, 78.0, List.of(), chains, "city"))
                .contains(new LocatedPlace("city", LocationType.CITY, "city", List.of("city", "st")));
        Map<String, List<Location>> closed = Map.of("city", chain(place("city", LocationType.CITY, false), state));
        assertThat(PointPlaceResolver.resolve(17.0, 78.0, List.of(), closed, "city")).isEmpty();
    }

    @Test
    void aCentreOutsideTheEarthIsRefused() {
        assertThatThrownBy(() -> new PlaceCentroid(95, 10, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new PlaceCentroid(10, 190, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new PlaceCentroid(10, 10, 0)).isInstanceOf(FranchiseException.class);
        assertThat(PlaceGeometry.distanceMetres(17.0, 78.0, 17.0, 78.0)).isZero();
    }
}
