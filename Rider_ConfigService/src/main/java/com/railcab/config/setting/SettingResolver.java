package com.railcab.config.setting;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.railcab.config.definition.model.ValueType;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.repository.ConfigValueRepository;
import com.railcab.config.setting.repository.ConfigVersionCounterRepository;

/**
 * Effective value of a setting: the CITY row (only when a city is given, the setting is city-overridable and the
 * row is ACTIVE and effective), else the GLOBAL row, else the catalog default. Only ACTIVE values take part;
 * scheduled ones have no effect until activated. Services read this through {@code /internal/resolve}.
 */
@Service
public class SettingResolver {

    /** Where a resolved value came from. */
    public enum Source { CITY, GLOBAL, DEFAULT }

    /** One resolved value. {@code version} is the version of the row it came from (0 for DEFAULT). */
    public record ResolvedValue(String value, ValueType type, Source source, long version) {
    }

    /** Result of a resolve call: the global counter at read time, the values, and requested keys that do not exist. */
    public record Resolution(long version, Map<String, ResolvedValue> values, List<String> unknownKeys) {
    }

    private final ConfigDefinitionRepository definitions;
    private final ConfigValueRepository values;
    private final ConfigVersionCounterRepository counter;
    private final Clock clock;

    public SettingResolver(ConfigDefinitionRepository definitions, ConfigValueRepository values,
                           ConfigVersionCounterRepository counter, Clock clock) {
        this.definitions = definitions;
        this.values = values;
        this.counter = counter;
        this.clock = clock;
    }

    /**
     * Resolves settings for a city.
     *
     * @param cityCode optional city code (case-insensitive); unknown cities simply have no overrides
     * @param keys     the keys wanted, or null/empty for every active setting
     */
    public Resolution resolve(String cityCode, Collection<String> keys) {
        String city = cityCode == null || cityCode.isBlank() ? null : cityCode.trim().toUpperCase();
        boolean all = keys == null || keys.isEmpty();
        long version = counter.current();
        List<ConfigDefinition> defs;
        List<String> unknown = new ArrayList<>();
        if (all) {
            defs = definitions.findAllActive();
        } else {
            defs = definitions.findByKeys(keys).stream().filter(ConfigDefinition::isActive).toList();
            Map<String, ConfigDefinition> found = new HashMap<>();
            defs.forEach(d -> found.put(d.getSettingKey(), d));
            keys.stream().filter(k -> !found.containsKey(k)).forEach(unknown::add);
        }
        List<String> wantedKeys = all ? null : defs.stream().map(ConfigDefinition::getSettingKey).toList();
        // The caller's organization (null = none): its own rows win over the shared ones, never another organization's.
        String tenantId = TenantAccess.stamp();
        Map<String, ConfigValue> global = new HashMap<>();
        Map<String, ConfigValue> cityRows = new HashMap<>();
        Map<String, ConfigValue> ownGlobal = new HashMap<>();
        Map<String, ConfigValue> ownCityRows = new HashMap<>();
        Instant now = clock.instant();
        for (ConfigValue row : values.findActiveForResolution(wantedKeys, city, tenantId)) {
            if (row.getEffectiveFrom() != null && row.getEffectiveFrom().isAfter(now)) {
                continue;
            }
            boolean own = row.getTenantId() != null;
            Map<String, ConfigValue> target = row.getScopeType() == ScopeType.GLOBAL
                    ? (own ? ownGlobal : global) : (own ? ownCityRows : cityRows);
            target.put(row.getSettingKey(), row);
        }
        Map<String, ResolvedValue> result = new LinkedHashMap<>();
        for (ConfigDefinition d : defs) {
            boolean cityUsable = city != null && d.isCityOverridable();
            ConfigValue ownCityRow = cityUsable ? ownCityRows.get(d.getSettingKey()) : null;
            ConfigValue cityRow = cityUsable ? cityRows.get(d.getSettingKey()) : null;
            ConfigValue ownGlobalRow = ownGlobal.get(d.getSettingKey());
            ConfigValue globalRow = global.get(d.getSettingKey());
            // Precedence: the organization's city row, its global row, the shared city row, the shared global row.
            if (ownCityRow != null) {
                result.put(d.getSettingKey(), new ResolvedValue(ownCityRow.getValue(), d.getValueType(), Source.CITY, ownCityRow.getVersion()));
            } else if (ownGlobalRow != null) {
                result.put(d.getSettingKey(), new ResolvedValue(ownGlobalRow.getValue(), d.getValueType(), Source.GLOBAL, ownGlobalRow.getVersion()));
            } else if (cityRow != null) {
                result.put(d.getSettingKey(), new ResolvedValue(cityRow.getValue(), d.getValueType(), Source.CITY, cityRow.getVersion()));
            } else if (globalRow != null) {
                result.put(d.getSettingKey(), new ResolvedValue(globalRow.getValue(), d.getValueType(), Source.GLOBAL, globalRow.getVersion()));
            } else {
                result.put(d.getSettingKey(), new ResolvedValue(d.getDefaultValue(), d.getValueType(), Source.DEFAULT, 0));
            }
        }
        return new Resolution(version, result, unknown);
    }

    /** Convenience: the effective value of one key, or null when the key is unknown. */
    public ResolvedValue resolveOne(String key, String cityCode) {
        return resolve(cityCode, List.of(key)).values().get(key);
    }
}
