package com.railcab.franchise.domain.commission;

import java.util.Optional;

import com.railcab.franchise.domain.rule.ScopeLevel;
import com.railcab.franchise.domain.rule.ScopeResolver.Resolved;

/**
 * What finding a commission plan gave when the place-type tier was taken into account.
 *
 * @param mode     the mode the lookup ran in
 * @param applied  the plan to use; in OFF and SHADOW this is always the plan found without the tier
 * @param withTier the plan the tier-aware lookup finds; empty when the tier was not looked up (OFF, or no place known) or nothing applies
 */
public record PlaceTypeTierComparison(PlaceTypeTierMode mode, Optional<Resolved<CommissionPlan>> applied,
                                      Optional<Resolved<CommissionPlan>> withTier) {

    /** The comparison of a lookup that did not use the tier. */
    public static PlaceTypeTierComparison untiered(PlaceTypeTierMode mode, Optional<Resolved<CommissionPlan>> applied) {
        return new PlaceTypeTierComparison(mode, applied, Optional.empty());
    }

    /** True when the tier-aware lookup finds another plan than the one applied. */
    public boolean differs() {
        String appliedId = applied.map(a -> a.rule().id()).orElse(null);
        return withTier.isPresent() && !withTier.get().rule().id().equals(appliedId);
    }

    /** True when the tier-aware lookup found its plan in the place-type level. */
    public boolean tierMatched() {
        return withTier.isPresent() && withTier.get().scope().level() == ScopeLevel.PLACE_TYPE_VERTICAL;
    }
}
