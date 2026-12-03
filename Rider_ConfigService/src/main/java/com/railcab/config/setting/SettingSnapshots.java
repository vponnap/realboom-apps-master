package com.railcab.config.setting;

import java.util.regex.Pattern;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.config.changerequest.CanonicalJson;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.config.setting.repository.ConfigValueRepository;

/**
 * The "state" of one setting in one scope as the maker-checker flow sees it: {@code {key, scope, cityCode, value,
 * version}}. {@code value} is the value in force (null if none) and {@code version} the version at which it was
 * set; when nothing is in force the version is the highest ever recorded for the scope (0 if none), so a value
 * that was removed and later re-added can never look like it did before. The same shape is sent to the Workflow
 * service as {@code before} and hashed again when the approval callback arrives.
 */
@Component
public class SettingSnapshots {

    private final ConfigValueRepository values;
    private final ConfigValueHistoryRepository history;
    private final ObjectMapper objectMapper;

    public SettingSnapshots(ConfigValueRepository values, ConfigValueHistoryRepository history, ObjectMapper objectMapper) {
        this.values = values;
        this.history = history;
        this.objectMapper = objectMapper;
    }

    /** Current value and version of a scope. */
    public State current(String key, ScopeType scope, String scopeId) {
        return current(key, scope, scopeId, null);
    }

    /** Current value and version of a scope of one organization (null = the shared scope). */
    public State current(String key, ScopeType scope, String scopeId, String tenantId) {
        return of(values.find(key, scope, scopeId, tenantId).orElse(null), key, scope, scopeId, tenantId);
    }

    /** State derived from an already loaded row (null row = nothing stored). */
    public State of(ConfigValue row, String key, ScopeType scope, String scopeId) {
        return of(row, key, scope, scopeId, null);
    }

    /** State derived from an already loaded row of one organization (null = the shared scope). */
    public State of(ConfigValue row, String key, ScopeType scope, String scopeId, String tenantId) {
        if (row != null && row.isInForce()) {
            return new State(row.getValue(), row.getVersion(), row.hasPending());
        }
        return new State(null, history.maxVersion(key, scope, scopeId, tenantId), row != null && row.hasPending());
    }

    /** The snapshot as a JSON object. */
    public ObjectNode node(String key, ScopeType scope, String scopeId, String value, long version) {
        return node(key, scope, scopeId, value, version, null);
    }

    /**
     * The snapshot as a JSON object; an organization's snapshot also carries its {@code tenantId} (a shared one does
     * not, so shared hashes are unchanged).
     */
    public ObjectNode node(String key, ScopeType scope, String scopeId, String value, long version, String tenantId) {
        ObjectNode node = objectMapper.createObjectNode();
        if (tenantId != null) {
            node.put(SettingConstants.SNAPSHOT_TENANT_ID, tenantId);
        }
        node.put(SettingConstants.SNAPSHOT_KEY, key);
        node.put(SettingConstants.SNAPSHOT_SCOPE, scope.name());
        if (scope == ScopeType.CITY) {
            node.put(SettingConstants.SNAPSHOT_CITY_CODE, scopeId);
        } else {
            node.putNull(SettingConstants.SNAPSHOT_CITY_CODE);
        }
        if (value == null) {
            node.putNull(SettingConstants.SNAPSHOT_VALUE);
        } else {
            node.put(SettingConstants.SNAPSHOT_VALUE, value);
        }
        node.put(SettingConstants.SNAPSHOT_VERSION, version);
        return node;
    }

    /** The snapshot as a plain map, ready to embed in a request body. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> map(ObjectNode node) {
        return objectMapper.convertValue(node, Map.class);
    }

    /** SHA-256 (hex) of the canonical JSON of the snapshot of {@code state}. */
    public String hash(String key, ScopeType scope, String scopeId, State state) {
        return hash(key, scope, scopeId, state, null);
    }

    /** SHA-256 (hex) of the canonical JSON of the snapshot of {@code state} for one organization (null = shared). */
    public String hash(String key, ScopeType scope, String scopeId, State state, String tenantId) {
        return CanonicalJson.sha256(node(key, scope, scopeId, state.value(), state.version(), tenantId));
    }

    /** Parses {@code "key|scope|cityCode"}; empty when it does not have that shape. */
    public static Optional<String[]> parseSubjectId(String subjectId) {
        if (subjectId == null) {
            return Optional.empty();
        }
        String[] parts = subjectId.split(Pattern.quote(SettingConstants.SUBJECT_ID_SEPARATOR), -1);
        return parts.length == 3 ? Optional.of(parts) : Optional.empty();
    }

    /** The value in force, its version, and whether a future change is waiting. */
    public record State(String value, long version, boolean hasPending) {
    }
}
