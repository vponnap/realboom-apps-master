package com.railcab.config.changerequest;

import com.railcab.config.metrics.MetricsConstants;
import java.time.Instant;
import java.time.format.DateTimeParseException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.ConfigException;
import com.railcab.config.metrics.ConfigMetrics;
import com.railcab.config.setting.ChangeModels.ApplyCommand;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.SettingConstants;
import com.railcab.config.setting.SettingSnapshots;
import com.railcab.config.setting.model.ChangeAction;
import com.railcab.config.setting.model.ScopeType;

/**
 * The owner side of the maker-checker contract: Rider_WorkflowService calls this after a checker approved a
 * change request. It verifies the call is about a config setting, rebuilds the target from the approved
 * {@code after} snapshot, and hands it to {@link SettingChangeService#apply} with the recomputed
 * {@code beforeHash}: a changed setting answers 409 (nothing applied), a repeated request id answers 200
 * without changing anything.
 *
 * <p>The maker is read from {@code after.maker} (written by this service when it submitted the request); the
 * checker is {@code approvedBy}.
 */
@Service
public class ChangeRequestApplyService {
    private static final Logger log = LoggerFactory.getLogger(ChangeRequestApplyService.class);

    private final SettingChangeService changes;
    private final ObjectMapper objectMapper;
    private final ConfigMetrics metrics;

    public ChangeRequestApplyService(SettingChangeService changes, ObjectMapper objectMapper, ConfigMetrics metrics) {
        this.changes = changes;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    /**
     * Applies an approved change.
     *
     * @param body the raw JSON payload Workflow sent
     * @return the outcome (APPLIED also for a repeat of an already applied request)
     * @throws ConfigException 400 malformed or invalid, 403 maker equals checker, 409 stale
     */
    public ChangeOutcome apply(String body) {
        JsonNode root = parse(body);
        String changeRequestId = text(root, ChangeRequestConstants.FIELD_CHANGE_REQUEST_ID);
        String beforeHash = text(root, ChangeRequestConstants.FIELD_BEFORE_HASH);
        String approvedBy = text(root, ChangeRequestConstants.FIELD_APPROVED_BY);
        if (changeRequestId == null || beforeHash == null) {
            throw reject("changeRequestId and beforeHash are required");
        }
        if (!SettingConstants.SUBJECT_TYPE.equals(text(root, ChangeRequestConstants.FIELD_SUBJECT_TYPE))) {
            throw reject("Unsupported subjectType");
        }
        JsonNode after = root.get(ChangeRequestConstants.FIELD_AFTER);
        if (after == null || !after.isObject()) {
            throw reject("after is required");
        }
        String key = text(after, SettingConstants.SNAPSHOT_KEY);
        String scopeText = text(after, SettingConstants.SNAPSHOT_SCOPE);
        if (key == null || scopeText == null) {
            throw reject("after must carry key and scope");
        }
        ScopeType scope;
        try {
            scope = ScopeType.valueOf(scopeText);
        } catch (IllegalArgumentException e) {
            throw reject("Unknown scope");
        }
        String cityCode = text(after, SettingConstants.SNAPSHOT_CITY_CODE);
        String tenantId = text(after, SettingConstants.SNAPSHOT_TENANT_ID);
        String scopeId = scope == ScopeType.CITY ? cityCode == null ? null : cityCode.toUpperCase() : "";
        if (scopeId == null) {
            throw reject("after must carry cityCode for a CITY scope");
        }
        String subjectId = text(root, ChangeRequestConstants.FIELD_SUBJECT_ID);
        String expectedSubject = key + SettingConstants.SUBJECT_ID_SEPARATOR + scope.name() + SettingConstants.SUBJECT_ID_SEPARATOR
                + (scope == ScopeType.CITY ? scopeId : "");
        if (subjectId != null && !subjectId.equalsIgnoreCase(expectedSubject)) {
            throw reject("subjectId does not match the approved snapshot");
        }
        JsonNode valueNode = after.get(SettingConstants.SNAPSHOT_VALUE);
        String newValue = valueNode == null || valueNode.isNull() ? null : valueNode.asText();
        ChangeAction action = action(text(after, SettingConstants.SNAPSHOT_ACTION), newValue);
        String maker = text(after, SettingConstants.SNAPSHOT_MAKER);
        if (maker != null && maker.equals(approvedBy)) {
            metrics.rejected(MetricsConstants.REASON_FORBIDDEN);
            throw new ConfigException("The maker cannot approve their own change", HttpStatus.FORBIDDEN);
        }
        Instant effectiveFrom = instant(text(after, SettingConstants.SNAPSHOT_EFFECTIVE_FROM));
        String reason = text(after, SettingConstants.SNAPSHOT_REASON);
        ApplyCommand command = new ApplyCommand(key, scope, scopeId, action, newValue,
                reason == null ? "Approved change request " + changeRequestId : reason, maker, approvedBy,
                changeRequestId, effectiveFrom, beforeHash, tenantId);
        ChangeOutcome outcome = changes.apply(command);
        log.info("config.changerequest.apply key={} scope={} changeRequestId={} status={}", key, scope, changeRequestId,
                outcome.status());
        return outcome;
    }

    private ChangeAction action(String declared, String newValue) {
        if (declared == null) {
            return newValue == null ? ChangeAction.REMOVE : ChangeAction.SET;
        }
        try {
            ChangeAction action = ChangeAction.valueOf(declared);
            if (action == ChangeAction.SCHEDULED_ACTIVATED || action == ChangeAction.SEED) {
                throw reject("Unsupported action");
            }
            return action;
        } catch (IllegalArgumentException e) {
            throw reject("Unknown action");
        }
    }

    private Instant instant(String text) {
        if (text == null) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            throw reject("effectiveFrom is not an ISO-8601 instant");
        }
    }

    private JsonNode parse(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root == null || !root.isObject()) {
                throw reject("The payload must be a JSON object");
            }
            return root;
        } catch (JsonProcessingException e) {
            throw reject("The payload is not valid JSON");
        }
    }

    private ConfigException reject(String message) {
        metrics.rejected(MetricsConstants.REASON_INVALID);
        return new ConfigException(message);
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }
}
