package com.railcab.franchise.domain.plan;

import java.util.List;
import java.util.Optional;

import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationRef;

/**
 * Chooses the plan for a place from the plans of one application, most specific first:
 * <ol>
 *   <li>the place's own plan;</li>
 *   <li>a type default for the place's own type under its nearest parent, then the next parent up, then the whole country;</li>
 *   <li>the own plan of the nearest parent place that has one, then the country's plan;</li>
 *   <li>the application's general plan.</li>
 * </ol>
 * Pure: it only looks at the candidates it is given.
 */
public final class PlanResolver {

    private PlanResolver() {
    }

    /**
     * @param chain      the place and its parents, as {@code [place, parent, grandparent...]}; empty to ask for the general plan only
     * @param candidates the application's plans of one organization that could apply (others are ignored)
     */
    public static Optional<ResolvedPlan> resolve(List<Location> chain, List<FranchisePlan> candidates) {
        List<LocationRef> path = path(chain);
        if (!chain.isEmpty()) {
            Location place = chain.get(0);
            Optional<ResolvedPlan> own = candidates.stream()
                    .filter(p -> p.scope() == PlanScope.PLACE && place.id().equals(p.locationId())).findFirst()
                    .map(p -> new ResolvedPlan(p, ResolutionRule.OWN, LocationRef.of(place), path));
            if (own.isPresent()) {
                return own;
            }
            for (Location parent : chain.subList(1, chain.size())) {
                Optional<FranchisePlan> typeDefault = candidates.stream().filter(p -> p.scope() == PlanScope.TYPE_DEFAULT
                        && p.scopeType() == place.type() && parent.id().equals(p.scopeLocationId())).findFirst();
                if (typeDefault.isPresent()) {
                    return Optional.of(new ResolvedPlan(typeDefault.get(), ResolutionRule.TYPE_DEFAULT, LocationRef.of(parent), path));
                }
            }
            Optional<FranchisePlan> countryDefault = candidates.stream().filter(p -> p.scope() == PlanScope.TYPE_DEFAULT
                    && p.scopeType() == place.type() && p.scopeLocationId() == null
                    && place.countryCode().equalsIgnoreCase(p.countryCode())).findFirst();
            if (countryDefault.isPresent()) {
                return Optional.of(new ResolvedPlan(countryDefault.get(), ResolutionRule.TYPE_DEFAULT, null, path));
            }
            for (Location parent : chain.subList(1, chain.size())) {
                Optional<FranchisePlan> inherited = candidates.stream()
                        .filter(p -> p.scope() == PlanScope.PLACE && parent.id().equals(p.locationId())).findFirst();
                if (inherited.isPresent()) {
                    return Optional.of(new ResolvedPlan(inherited.get(), ResolutionRule.PARENT, LocationRef.of(parent), path));
                }
            }
            Optional<FranchisePlan> country = candidates.stream()
                    .filter(p -> p.scope() == PlanScope.COUNTRY && place.countryCode().equalsIgnoreCase(p.countryCode())).findFirst();
            if (country.isPresent()) {
                return Optional.of(new ResolvedPlan(country.get(), ResolutionRule.PARENT, null, path));
            }
        }
        return candidates.stream().filter(p -> p.scope() == PlanScope.GENERAL).findFirst()
                .map(p -> new ResolvedPlan(p, ResolutionRule.GENERAL, null, path));
    }

    /** The place's path, top first. */
    public static List<LocationRef> path(List<Location> chain) {
        return chain.reversed().stream().map(LocationRef::of).toList();
    }
}
