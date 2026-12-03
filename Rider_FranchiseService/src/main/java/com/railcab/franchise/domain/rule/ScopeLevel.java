package com.railcab.franchise.domain.rule;

/** How widely a money rule applies. Declaration order is the precedence: the first level that has a rule in force wins. */
public enum ScopeLevel {
    /** One franchise (optionally for one vertical). */
    FRANCHISE,
    /**
     * A named plan (fee schedule, commission plan or referral plan) that franchise packages pick by name. It applies to a franchise
     * whose application is linked to it, after the franchise's own rules and before the city, place type, vertical and platform ones.
     */
    PLAN,
    /** One city for one vertical. */
    CITY_VERTICAL,
    /**
     * One kind of place (state, district, city ...) for one vertical, optionally within one country. Only commission plans have it:
     * it is used when the franchise's place has the type and no franchise or city rule is in force.
     */
    PLACE_TYPE_VERTICAL,
    /**
     * One kind of event (for example a booking or a membership sale) for one vertical. Only commission plans have it: it is used when
     * the posting carries the event type and no franchise, named, city or place-type rule is in force. The other levels that name a
     * vertical (FRANCHISE, PLAN, CITY_VERTICAL, PLACE_TYPE_VERTICAL) may also carry an event type: there the event row wins over the same
     * level's row without one.
     */
    EVENT_TYPE_VERTICAL,
    /** One vertical everywhere. */
    VERTICAL,
    /** The platform default. */
    PLATFORM
}
