package com.railcab.config.setting;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.railcab.config.common.ConfigException;
import com.railcab.config.common.PageResult;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.setting.dto.HistoryView;
import com.railcab.config.setting.dto.SettingDetail;
import com.railcab.config.setting.dto.SettingSummary;
import com.railcab.config.setting.dto.ValueView;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.config.setting.repository.ConfigValueRepository;

/** Read side of the admin API: settings list, one setting in full, and history. */
@Service
public class SettingQueryService {

    private final ConfigDefinitionRepository definitions;
    private final ConfigValueRepository values;
    private final ConfigValueHistoryRepository history;
    private final SettingViewMapper mapper;

    public SettingQueryService(ConfigDefinitionRepository definitions, ConfigValueRepository values,
                               ConfigValueHistoryRepository history, SettingViewMapper mapper) {
        this.definitions = definitions;
        this.values = values;
        this.history = history;
        this.mapper = mapper;
    }

    /**
     * Lists active settings with their global value and number of city overrides.
     *
     * @param category exact category, or null
     * @param q        case-insensitive text matched against key and description, or null
     * @param risk     LOW or HIGH, or null
     */
    public PageResult<SettingSummary> list(String category, String q, Risk risk, int page, int size) {
        String tenantId = TenantAccess.stamp();
        // The organization's own global value wins over the shared one.
        Map<String, ConfigValue> global = values.findGlobal(tenantId).stream()
                .collect(Collectors.toMap(ConfigValue::getSettingKey, v -> v, SettingQueryService::ownFirst));
        Map<String, Long> overrides = values.countCityOverridesByKey(tenantId);
        String needle = q == null || q.isBlank() ? null : q.trim().toLowerCase();
        List<SettingSummary> all = definitions.findAllActive().stream()
                .filter(d -> category == null || category.isBlank() || d.getCategory().equalsIgnoreCase(category))
                .filter(d -> risk == null || d.getRisk() == risk)
                .filter(d -> needle == null || d.getSettingKey().toLowerCase().contains(needle)
                        || (d.getDescription() != null && d.getDescription().toLowerCase().contains(needle)))
                .map(d -> summary(d, global.get(d.getSettingKey()), overrides.getOrDefault(d.getSettingKey(), 0L)))
                .toList();
        return PageResult.ofList(all, page, size);
    }

    /** One setting with its global value, all city overrides and the latest changes. */
    public SettingDetail detail(String key) {
        ConfigDefinition d = definitions.findByKey(key).orElseThrow(() -> ConfigException.notFound("Unknown setting " + key));
        String tenantId = TenantAccess.stamp();
        List<ConfigValue> rows = values.findByKey(key, tenantId);
        ConfigValue global = rows.stream().filter(v -> v.getScopeType() == ScopeType.GLOBAL)
                .reduce(SettingQueryService::ownFirst).orElse(null);
        List<ValueView> cities = rows.stream().filter(v -> v.getScopeType() == ScopeType.CITY)
                .collect(Collectors.toMap(ConfigValue::getScopeId, v -> v, SettingQueryService::ownFirst)).values().stream()
                .sorted(Comparator.comparing(ConfigValue::getScopeId)).map(mapper::value).toList();
        List<HistoryView> recent = history.findRecent(key, SettingConstants.RECENT_CHANGES, tenantId).stream()
                .map(mapper::history).toList();
        return new SettingDetail(mapper.definition(d), mapper.value(global), effective(d, global), cities, recent);
    }

    /** History of a key, newest first; {@code cityCode} empty with scope GLOBAL, null scope = all scopes. */
    public PageResult<HistoryView> history(String key, ScopeType scope, String cityCode, int page, int size) {
        definitions.findByKey(key).orElseThrow(() -> ConfigException.notFound("Unknown setting " + key));
        String scopeId = scope == null ? null : scope == ScopeType.GLOBAL ? "" : cityCode == null || cityCode.isBlank() ? null
                : cityCode.trim().toUpperCase();
        var result = history.findByKey(key, scope, scopeId, TenantAccess.stamp(), page, size);
        return new PageResult<>(result.content().stream().map(mapper::history).toList(), result.totalElements(),
                result.totalPages(), result.size(), result.number(), result.numberOfElements(), result.first(),
                result.last(), result.empty());
    }

    /** Of two rows for the same key and scope, the one owned by an organization wins over the shared one. */
    private static ConfigValue ownFirst(ConfigValue a, ConfigValue b) {
        return a.getTenantId() != null ? a : b;
    }

    private SettingSummary summary(ConfigDefinition d, ConfigValue global, long overrides) {
        return new SettingSummary(mapper.definition(d), mapper.value(global), effective(d, global), overrides);
    }

    private String effective(ConfigDefinition d, ConfigValue global) {
        return global != null && global.isInForce() ? global.getValue() : d.getDefaultValue();
    }
}
