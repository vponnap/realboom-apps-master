package com.railcab.franchise.domain.plan;

/** What a franchise plan covers. */
public enum PlanScope {
    /** The application's fallback plan: no country, no place. */
    GENERAL,
    /** One whole country (first-release plans with only a country). */
    COUNTRY,
    /** One place (a plan is the place's own: one per place per application). */
    PLACE,
    /** Every place of one type under a place, or in a country: "all towns under district X". */
    TYPE_DEFAULT
}
