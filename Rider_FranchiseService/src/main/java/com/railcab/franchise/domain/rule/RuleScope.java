package com.railcab.franchise.domain.rule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;

/**
 * Where a money rule (fee, commission plan, referral plan, payout rule) applies. Codes are kept upper-case and blank
 * parts are empty strings, so one scope has exactly one spelling. The rules that hold for each level:
 * PLATFORM has no other part; VERTICAL needs a vertical; CITY_VERTICAL needs a city and a vertical;
 * FRANCHISE needs a franchise id and may name a vertical; PLACE_TYPE_VERTICAL (commission plans only) needs a place type and a
 * vertical and may name a country (blank: every country). {@code placeType} and {@code countryCode} belong to that level alone.
 * EVENT_TYPE_VERTICAL (commission plans only) needs an event type and a vertical and nothing else. {@code eventType} (commission
 * plans only, upper case letters, digits and underscores) may also narrow a FRANCHISE, PLAN, CITY_VERTICAL or PLACE_TYPE_VERTICAL scope
 * that names a vertical, so the same place can have one plan per kind of event (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D10);
 * VERTICAL and PLATFORM scopes never carry one (the vertical's event plan is the EVENT_TYPE_VERTICAL level).
 * PLAN (fee schedules, commission and referral plans) needs a plan code and a vertical and nothing else; {@code planCode} belongs to
 * that level alone and is upper case letters, digits and underscores.
 */
public record RuleScope(ScopeLevel level, String franchiseId, String cityCode, String vertical, LocationType placeType, String countryCode,
                        String planCode, String eventType) {

    /** The levels a commission plan may narrow to one event type (EVENT_TYPE_VERTICAL always has one). */
    public static final Set<ScopeLevel> EVENT_NARROWED_LEVELS = Collections.unmodifiableSet(EnumSet.of(ScopeLevel.FRANCHISE, ScopeLevel.PLAN,
            ScopeLevel.CITY_VERTICAL, ScopeLevel.PLACE_TYPE_VERTICAL, ScopeLevel.EVENT_TYPE_VERTICAL));

    /** Upper case letters, digits and underscores, starting with a letter or digit, at most 60 characters. */
    public static final String PLAN_CODE_PATTERN = "[A-Z0-9][A-Z0-9_]{0,59}";

    /** A scope with no place type and no country (every level except PLACE_TYPE_VERTICAL and PLAN). */
    public RuleScope(ScopeLevel level, String franchiseId, String cityCode, String vertical) {
        this(level, franchiseId, cityCode, vertical, null, null, null);
    }

    /** A scope with no event type (every level except EVENT_TYPE_VERTICAL). */
    public RuleScope(ScopeLevel level, String franchiseId, String cityCode, String vertical, LocationType placeType, String countryCode,
                     String planCode) {
        this(level, franchiseId, cityCode, vertical, placeType, countryCode, planCode, null);
    }

    /** A scope with no plan code (every level except PLAN). */
    public RuleScope(ScopeLevel level, String franchiseId, String cityCode, String vertical, LocationType placeType, String countryCode) {
        this(level, franchiseId, cityCode, vertical, placeType, countryCode, null);
    }

    public RuleScope {
        if (level == null) {
            throw FranchiseException.invalid("The scope level is required");
        }
        franchiseId = franchiseId == null ? "" : franchiseId.trim();
        cityCode = cityCode == null ? "" : cityCode.trim().toUpperCase(Locale.ROOT);
        vertical = vertical == null ? "" : vertical.trim().toUpperCase(Locale.ROOT);
        countryCode = countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT);
        if (!countryCode.isEmpty() && !countryCode.matches("[A-Z]{2}")) {
            throw FranchiseException.invalid("The country must be a two-letter country code");
        }
        planCode = planCode == null ? "" : planCode.trim().toUpperCase(Locale.ROOT);
        if (!planCode.isEmpty() && !planCode.matches(PLAN_CODE_PATTERN)) {
            throw FranchiseException.invalid("A plan code is upper case letters, digits and underscores, at most 60 characters");
        }
        eventType = eventType == null ? "" : eventType.trim().toUpperCase(Locale.ROOT);
        if (!eventType.isEmpty() && !eventType.matches(PLAN_CODE_PATTERN)) {
            throw FranchiseException.invalid("An event type is upper case letters, digits and underscores, at most 60 characters");
        }
        if (!eventType.isEmpty() && (!EVENT_NARROWED_LEVELS.contains(level) || vertical.isEmpty())) {
            throw FranchiseException.invalid("An event type needs a vertical and can be set on a franchise, named plan, city, place type or"
                    + " event type scope, not on a " + level + " scope");
        }
        boolean ok = switch (level) {
            case PLATFORM -> franchiseId.isEmpty() && cityCode.isEmpty() && vertical.isEmpty();
            case VERTICAL -> franchiseId.isEmpty() && cityCode.isEmpty() && !vertical.isEmpty();
            case CITY_VERTICAL -> franchiseId.isEmpty() && !cityCode.isEmpty() && !vertical.isEmpty();
            case FRANCHISE -> !franchiseId.isEmpty() && cityCode.isEmpty();
            case PLACE_TYPE_VERTICAL -> franchiseId.isEmpty() && cityCode.isEmpty() && !vertical.isEmpty() && placeType != null;
            case EVENT_TYPE_VERTICAL -> franchiseId.isEmpty() && cityCode.isEmpty() && !vertical.isEmpty() && !eventType.isEmpty();
            case PLAN -> franchiseId.isEmpty() && cityCode.isEmpty() && !vertical.isEmpty() && !planCode.isEmpty();
        } && (level == ScopeLevel.PLACE_TYPE_VERTICAL || (placeType == null && countryCode.isEmpty()))
                && (level == ScopeLevel.PLAN || planCode.isEmpty());
        if (!ok) {
            throw FranchiseException.invalid("A " + level + " scope " + switch (level) {
                case PLATFORM -> "has no franchise, city or vertical";
                case VERTICAL -> "needs a vertical and nothing else";
                case CITY_VERTICAL -> "needs a city and a vertical and no franchise";
                case FRANCHISE -> "needs a franchise id, may name a vertical and has no city";
                case PLACE_TYPE_VERTICAL -> "needs a place type and a vertical, may name a country and has no franchise or city";
                case EVENT_TYPE_VERTICAL -> "needs an event type and a vertical and nothing else";
                case PLAN -> "needs a plan code and a vertical and nothing else";
            });
        }
    }

    public static RuleScope platform() {
        return new RuleScope(ScopeLevel.PLATFORM, null, null, null);
    }

    public static RuleScope ofVertical(String vertical) {
        return new RuleScope(ScopeLevel.VERTICAL, null, null, vertical);
    }

    public static RuleScope ofCity(String cityCode, String vertical) {
        return new RuleScope(ScopeLevel.CITY_VERTICAL, null, cityCode, vertical);
    }

    /** The commission plan of one place type for a vertical; {@code countryCode} blank for every country. */
    public static RuleScope ofPlaceType(LocationType placeType, String countryCode, String vertical) {
        return new RuleScope(ScopeLevel.PLACE_TYPE_VERTICAL, null, null, vertical, placeType, countryCode);
    }

    /** The commission plan of one event type for a vertical. */
    public static RuleScope ofEventType(String eventType, String vertical) {
        return new RuleScope(ScopeLevel.EVENT_TYPE_VERTICAL, null, null, vertical, null, null, null, eventType);
    }

    public static RuleScope ofFranchise(String franchiseId, String vertical) {
        return new RuleScope(ScopeLevel.FRANCHISE, franchiseId, null, vertical);
    }

    /** A named plan of a vertical, picked by franchise packages. */
    public static RuleScope ofPlan(String planCode, String vertical) {
        return new RuleScope(ScopeLevel.PLAN, null, null, vertical, null, null, planCode);
    }

    /**
     * This scope narrowed to one event type, or this scope unchanged when {@code eventType} is blank. Only FRANCHISE, PLAN,
     * CITY_VERTICAL and PLACE_TYPE_VERTICAL scopes with a vertical can be narrowed (see {@link #EVENT_NARROWED_LEVELS}).
     */
    public RuleScope withEventType(String eventType) {
        if (eventType == null || eventType.isBlank()) {
            return this;
        }
        return new RuleScope(level, franchiseId, cityCode, vertical, placeType, countryCode, planCode, eventType);
    }

    /** True when this scope can get an event row of its own: it names a vertical, has no event type yet and is not VERTICAL or PLATFORM. */
    public boolean narrowable() {
        return level != ScopeLevel.EVENT_TYPE_VERTICAL && EVENT_NARROWED_LEVELS.contains(level) && !vertical.isEmpty() && eventType.isEmpty();
    }

    /**
     * {@code candidates} with the named plan the franchise is linked to inserted right after the franchise's own scopes, or unchanged
     * when it is linked to none.
     */
    public static List<RuleScope> withLinkedPlan(List<RuleScope> candidates, RuleScope linkedPlan) {
        return withLinkedPlan(candidates, linkedPlan, null);
    }

    /**
     * As {@link #withLinkedPlan(List, RuleScope)}, with the linked plan's own row for {@code eventType} right before it (when an event
     * type is given), so a named plan's event row beats the same named plan without one.
     */
    public static List<RuleScope> withLinkedPlan(List<RuleScope> candidates, RuleScope linkedPlan, String eventType) {
        if (linkedPlan == null) {
            return candidates;
        }
        List<RuleScope> scopes = new ArrayList<>(candidates);
        int at = 0;
        while (at < scopes.size() && scopes.get(at).level() == ScopeLevel.FRANCHISE) {
            at++;
        }
        scopes.add(at, linkedPlan);
        if (eventType != null && !eventType.isBlank() && linkedPlan.narrowable()) {
            scopes.add(at, linkedPlan.withEventType(eventType));
        }
        return scopes;
    }

    /**
     * The scopes to look in, most specific first: the franchise with the vertical, the franchise for any vertical, the
     * city with the vertical, the vertical, the platform. A level whose inputs are missing is left out.
     */
    public static List<RuleScope> precedence(String franchiseId, String cityCode, String vertical) {
        return precedence(franchiseId, cityCode, vertical, null, null);
    }

    /**
     * As {@link #precedence(String, String, String)} with the place-type tier between the city and the vertical: the plan of the place's
     * type for its own country, then the one for the type in every country. Left out when {@code placeType} or the vertical is missing.
     */
    public static List<RuleScope> precedence(String franchiseId, String cityCode, String vertical, LocationType placeType, String countryCode) {
        return precedence(franchiseId, cityCode, vertical, placeType, countryCode, null);
    }

    /**
     * As the place-type precedence, for a posting of {@code eventType} (null or blank: none). The order of the levels is unchanged;
     * inside each level that names the vertical, the row for the posting's event type comes right before the row without one:
     * franchise + vertical + event, franchise + vertical, franchise (any vertical), city + vertical + event, city + vertical, place type
     * in the country + event, place type in the country, place type anywhere + event, place type anywhere, the vertical's event plan
     * (EVENT_TYPE_VERTICAL), the vertical, the platform. The named plan the franchise is linked to is added by
     * {@link #withLinkedPlan(List, RuleScope, String)} (its event row first, then itself) right after the franchise's scopes.
     */
    public static List<RuleScope> precedence(String franchiseId, String cityCode, String vertical, LocationType placeType, String countryCode,
                                             String eventType) {
        boolean hasFranchise = franchiseId != null && !franchiseId.isBlank();
        boolean hasVertical = vertical != null && !vertical.isBlank();
        boolean hasCity = cityCode != null && !cityCode.isBlank();
        String event = hasVertical && eventType != null && !eventType.isBlank() ? eventType : null;
        List<RuleScope> scopes = new ArrayList<>();
        if (hasFranchise && hasVertical) {
            addWithEvent(scopes, ofFranchise(franchiseId, vertical), event);
        }
        if (hasFranchise) {
            scopes.add(ofFranchise(franchiseId, null));
        }
        if (hasCity && hasVertical) {
            addWithEvent(scopes, ofCity(cityCode, vertical), event);
        }
        if (hasVertical && placeType != null) {
            if (countryCode != null && !countryCode.isBlank()) {
                addWithEvent(scopes, ofPlaceType(placeType, countryCode, vertical), event);
            }
            addWithEvent(scopes, ofPlaceType(placeType, null, vertical), event);
        }
        if (event != null) {
            scopes.add(ofEventType(event, vertical));
        }
        if (hasVertical) {
            scopes.add(ofVertical(vertical));
        }
        scopes.add(platform());
        return scopes;
    }

    /** Adds {@code scope}, preceded by its row for {@code eventType} when one is given. */
    private static void addWithEvent(List<RuleScope> scopes, RuleScope scope, String eventType) {
        if (eventType != null) {
            scopes.add(scope.withEventType(eventType));
        }
        scopes.add(scope);
    }
}
