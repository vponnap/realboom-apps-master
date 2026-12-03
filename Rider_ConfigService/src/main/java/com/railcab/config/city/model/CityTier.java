package com.railcab.config.city.model;

/**
 * Size class of a city. Only used to suggest starting values in the admin screen; behaviour always comes from the
 * settings, never from the tier itself.
 */
public enum CityTier {
    METRO,
    TIER_2,
    TIER_3,
    TOWN
}
