package com.railcab.config.content.appversion;

import com.railcab.config.common.CommonConstants;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.AdminPaging;
import com.railcab.config.common.CommonRequestMapper;
import com.railcab.config.common.CommonRequestObject;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.RequestObjectType;
import com.railcab.config.content.appversion.AppVersionDtos.AppVersionRequest;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Admin CRUD of the per-app minimum and latest versions. Changes are immediate. */
@RestController
@RequestMapping("/api/v1/config/app-versions")
@Tag(name = "App versions", description = "Minimum / latest app versions and forced updates.")
public class AppVersionController {

    private final AppVersionService versions;
    private final CommonRequestMapper requestMapper;

    public AppVersionController(AppVersionService versions, CommonRequestMapper requestMapper) {
        this.versions = versions;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List app versions")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String app,
                                                     @RequestParam(required = false) String platform,
                                                     @RequestParam(required = false) String cityCode,
                                                     @RequestParam(required = false) Boolean active,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(versions.list(app, platform, cityCode, active,
                AdminPaging.index(page), AdminPaging.size(pageSize))));
    }

    @Operation(summary = "Get an app version")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable Long id) {
        return ResponseEntity.ok(CommonResponseObject.success(versions.get(id)));
    }

    @Operation(summary = "Create an app version", description = "Request payload is an AppVersionRequest.")
    @RequestObjectType(AppVersionRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        AppVersionRequest request = requestMapper.requireRequestObject(commonRequest, AppVersionRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(versions.create(request, CurrentUser.requireId())));
    }

    @Operation(summary = "Replace an app version", description = "Request payload is an AppVersionRequest.")
    @RequestObjectType(AppVersionRequest.class)
    @PutMapping("/{id}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable Long id,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        AppVersionRequest request = requestMapper.requireRequestObject(commonRequest, AppVersionRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(versions.update(id, request, CurrentUser.requireId())));
    }

    @Operation(summary = "Delete an app version")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable Long id) {
        versions.delete(id);
        return ResponseEntity.ok(CommonResponseObject.success(CommonConstants.DELETED_MESSAGE, null));
    }
}
