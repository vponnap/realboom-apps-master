package com.railcab.config.catalog;

import java.util.List;

import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;

/**
 * One parsed entry of {@code config-definitions.json}.
 *
 * @param key             unique setting key, e.g. {@code dispatch.offerTtlSeconds}
 * @param valueType       data type
 * @param defaultValue    the value in force when no override exists (as text)
 * @param min             lower bound (numbers) or minimum length (STRING), null if none
 * @param max             upper bound (numbers) or maximum length (STRING), null if none
 * @param enumValues      allowed values (ENUM only)
 * @param unit            display unit, may be null
 * @param category        grouping shown in the admin UI
 * @param description     what the setting does
 * @param risk            LOW applies immediately; HIGH needs maker-checker approval
 * @param cityOverridable whether a city may override the global value
 * @param ownerService    the service that reads the setting
 * @param wave            optional rollout wave (documentation)
 * @param consumerReadiness optional note on whether the owner already reads the value live
 * @param seed            false skips first-run seeding of the default (default true)
 * @param active          false retires the setting (kept, not resolvable or settable); default true
 */
public record CatalogEntry(String key, ValueType valueType, String defaultValue, String min, String max,
                           List<String> enumValues, String unit, String category, String description, Risk risk,
                           boolean cityOverridable, String ownerService, Integer wave, String consumerReadiness,
                           boolean seed, boolean active) {
}
