package com.railcab.franchise.domain.plan;

/** Which rule gave the plan that applies to a place, most specific first. */
public enum ResolutionRule {
    /** The place's own plan. */
    OWN,
    /** A type default for the place's type, under its nearest parent, or country-wide. */
    TYPE_DEFAULT,
    /** The own plan of the nearest parent place that has one (or the country's plan). */
    PARENT,
    /** The application's general plan. */
    GENERAL
}
