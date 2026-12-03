package com.railcab.franchise.domain.location;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the deepest place containing a map point, from approximate centres and radii (the reference has no boundaries).
 *
 * <p><b>Approximation.</b> A place "contains" a point when the point is within the place's radius of its centre
 * ({@link PlaceCentroid#effectiveRadius}). Starting at the anchor (the city that contains the point, as the organization's operating
 * cities say) or, without one, at the top, the walk goes down one level at a time: among the matching places directly below the
 * current one (no other matching place in between) it takes the one whose centre is nearest relative to its radius, and stops when
 * none matches. So circles of neighbouring wards may overlap and the nearest centre wins; a place without a centre is never matched
 * by a point (its children still can be, through the walk), and an inactive place, or one under an inactive place, is skipped.
 * Pure: no state, no I/O.
 */
public final class PointPlaceResolver {

    private PointPlaceResolver() {
    }

    /**
     * @param candidates the places with a centre near the point ({@link PlaceGeometryStore#near})
     * @param chains     each candidate's chain (and the anchor's), as {@link LocationStore#chains}: {@code [place, parent, ...]}
     * @param anchorId   the place the point is known to be in (the city), or null to start at the top
     * @return the deepest place found; the anchor itself when nothing below it matches; empty when nothing matches at all (or the
     *         anchor is unknown or not usable)
     */
    public static Optional<LocatedPlace> resolve(double lat, double lng, Collection<PlaceGeometryStore.PlaceCandidate> candidates,
                                                 Map<String, List<Location>> chains, String anchorId) {
        if (anchorId != null && !usable(chains.get(anchorId))) {
            return Optional.empty();
        }
        List<Match> inside = candidates.stream()
                .filter(c -> usable(chains.get(c.id())))
                .map(c -> new Match(c.id(), PlaceGeometry.distanceMetres(lat, lng, c.centroid().lat(), c.centroid().lng())
                        / c.centroid().effectiveRadius(c.type())))
                .filter(m -> m.ratio() <= 1.0)
                .filter(m -> anchorId == null || ids(chains.get(m.id())).contains(anchorId))
                .toList();
        Set<String> reachable = new HashSet<>();
        inside.forEach(m -> reachable.add(m.id()));
        if (anchorId != null) {
            reachable.add(anchorId);
        }
        String current = anchorId;
        while (true) {
            String from = current;
            Optional<Match> next = inside.stream()
                    .filter(m -> !m.id().equals(from))
                    .filter(m -> java.util.Objects.equals(nearestReachableAncestor(chains.get(m.id()), reachable), from))
                    .min(Comparator.comparingDouble(Match::ratio).thenComparing(Match::id));
            if (next.isEmpty()) {
                break;
            }
            current = next.get().id();
        }
        if (current == null) {
            return Optional.empty();
        }
        List<Location> chain = chains.get(current);
        Location place = chain.get(0);
        return Optional.of(new LocatedPlace(place.id(), place.type(), place.name(), ids(chain)));
    }

    private record Match(String id, double ratio) {
    }

    /** The first place above the given one (skipping itself) that is in {@code reachable}; null when there is none. */
    private static String nearestReachableAncestor(List<Location> chain, Set<String> reachable) {
        for (int i = 1; i < chain.size(); i++) {
            if (reachable.contains(chain.get(i).id())) {
                return chain.get(i).id();
            }
        }
        return null;
    }

    private static boolean usable(List<Location> chain) {
        return chain != null && !chain.isEmpty() && chain.stream().allMatch(Location::active);
    }

    private static List<String> ids(List<Location> chain) {
        return chain == null ? List.of() : chain.stream().map(Location::id).toList();
    }
}
