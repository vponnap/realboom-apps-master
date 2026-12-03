package com.railcab.config.setting;

import com.railcab.config.security.TenantConstants;
import com.railcab.config.common.CommonConstants;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.AdminPaging;
import com.railcab.config.common.CommonRequestMapper;
import com.railcab.config.common.CommonRequestObject;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.ConfigException;
import com.railcab.config.common.RequestObjectType;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.security.CurrentUser;
import com.railcab.config.setting.ChangeModels.Actor;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.dto.RollbackRequest;
import com.railcab.config.setting.dto.SetSettingRequest;
import com.railcab.config.setting.model.ScopeType;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Admin API of the managed settings. A LOW risk change answers 200 (applied or scheduled); a HIGH risk change is
 * sent to maker-checker and answers 202 with the change request id, leaving the value untouched until approval.
 * Privileges are enforced at the gateway; the caller's bearer token is forwarded to Workflow so the admin is
 * the maker.
 */
@RestController
@RequestMapping("/api/v1/config/settings")
@Tag(name = "Settings", description = "Admin-managed business settings with per-city overrides.")
public class SettingsController {

    private final SettingQueryService queries;
    private final SettingChangeService changes;
    private final SettingRequestMapper mapper;
    private final CommonRequestMapper requestMapper;

    public SettingsController(SettingQueryService queries, SettingChangeService changes, SettingRequestMapper mapper,
                              CommonRequestMapper requestMapper) {
        this.queries = queries;
        this.changes = changes;
        this.mapper = mapper;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List settings", description = "Definition, global value and number of city overrides.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String category,
                                                     @RequestParam(required = false) String q,
                                                     @RequestParam(required = false) Risk risk,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(queries.list(AdminPaging.text(category), q, risk,
                AdminPaging.index(page), AdminPaging.size(pageSize))));
    }

    @Operation(summary = "Get a setting", description = "Definition, global value, all city overrides and the last changes.")
    @GetMapping("/{key}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String key) {
        return ResponseEntity.ok(CommonResponseObject.success(queries.detail(key)));
    }

    @Operation(summary = "Change a setting",
            description = "Request payload is a SetSettingRequest. 200 when applied or scheduled (LOW risk); "
                    + "202 with changeRequestId when a HIGH risk change was sent for approval.")
    @RequestObjectType(SetSettingRequest.class)
    @PutMapping("/{key}")
    public ResponseEntity<CommonResponseObject> set(@PathVariable String key,
                                                    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                                    @Valid @RequestBody CommonRequestObject commonRequest) {
        SetSettingRequest request = requestMapper.requireRequestObject(commonRequest, SetSettingRequest.class);
        ChangeOutcome outcome = changes.set(key, request.scope(), request.cityCode(), mapper.valueText(request.value()),
                request.reason(), mapper.instant(request.effectiveFrom()), actor(authorization));
        return answer(outcome);
    }

    @Operation(summary = "Remove a city override", description = "Same risk rule as a change; the reason is required.")
    @DeleteMapping("/{key}/cities/{cityCode}")
    public ResponseEntity<CommonResponseObject> removeOverride(@PathVariable String key, @PathVariable String cityCode,
                                                               @RequestParam String reason,
                                                               @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return answer(changes.remove(key, ScopeType.CITY, cityCode, reason, actor(authorization)));
    }

    @Operation(summary = "Setting history", description = "Every applied change of the key, newest first.")
    @GetMapping("/{key}/history")
    public ResponseEntity<CommonResponseObject> history(@PathVariable String key,
                                                        @RequestParam(required = false) ScopeType scope,
                                                        @RequestParam(required = false) String cityCode,
                                                        @RequestParam(required = false) Integer page,
                                                        @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(queries.history(key, scope, cityCode,
                AdminPaging.index(page), AdminPaging.size(pageSize))));
    }

    @Operation(summary = "Roll a setting back",
            description = "Request payload is a RollbackRequest. Restores the value the scope had after the given "
                    + "version or history entry. Same risk rule as a change.")
    @RequestObjectType(RollbackRequest.class)
    @PostMapping("/{key}/rollback")
    public ResponseEntity<CommonResponseObject> rollback(@PathVariable String key,
                                                         @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                                         @Valid @RequestBody CommonRequestObject commonRequest) {
        RollbackRequest request = requestMapper.requireRequestObject(commonRequest, RollbackRequest.class);
        return answer(changes.rollback(key, request.scope(), request.cityCode(), request.toVersion(), request.historyId(),
                request.reason(), actor(authorization)));
    }

    private ResponseEntity<CommonResponseObject> answer(ChangeOutcome outcome) {
        String message = outcome.status() == ChangeOutcome.Status.PENDING_APPROVAL ? "Submitted for approval" : CommonConstants.SUCCESS_MESSAGE;
        return ResponseEntity.status(mapper.httpStatus(outcome))
                .body(CommonResponseObject.success(message, mapper.view(outcome)));
    }

    private Actor actor(String authorization) {
        String userId = CurrentUser.requireId();
        if (authorization == null || !authorization.startsWith(TenantConstants.BEARER_PREFIX)) {
            throw new ConfigException("Bearer token required", org.springframework.http.HttpStatus.UNAUTHORIZED);
        }
        return new Actor(userId, authorization.substring(TenantConstants.BEARER_PREFIX.length()));
    }
}
