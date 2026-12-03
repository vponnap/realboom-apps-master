package com.railcab.config.content.banner;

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
import com.railcab.config.content.banner.BannerDtos.BannerRequest;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Admin CRUD of banners. Changes are immediate. */
@RestController
@RequestMapping("/api/v1/config/banners")
@Tag(name = "Banners", description = "Promotional banners shown in the apps.")
public class BannerController {

    private final BannerService banners;
    private final CommonRequestMapper requestMapper;

    public BannerController(BannerService banners, CommonRequestMapper requestMapper) {
        this.banners = banners;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List banners")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String audience,
                                                     @RequestParam(required = false) String cityCode,
                                                     @RequestParam(required = false) String language,
                                                     @RequestParam(required = false) Boolean active,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(banners.list(AdminPaging.text(q), AdminPaging.text(audience),
                cityCode, language, active, AdminPaging.index(page), AdminPaging.size(pageSize))));
    }

    @Operation(summary = "Get a banner")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable Long id) {
        return ResponseEntity.ok(CommonResponseObject.success(banners.get(id)));
    }

    @Operation(summary = "Create a banner", description = "Request payload is a BannerRequest.")
    @RequestObjectType(BannerRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        BannerRequest request = requestMapper.requireRequestObject(commonRequest, BannerRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(banners.create(request, CurrentUser.requireId())));
    }

    @Operation(summary = "Replace a banner", description = "Request payload is a BannerRequest.")
    @RequestObjectType(BannerRequest.class)
    @PutMapping("/{id}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable Long id,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        BannerRequest request = requestMapper.requireRequestObject(commonRequest, BannerRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(banners.update(id, request, CurrentUser.requireId())));
    }

    @Operation(summary = "Delete a banner")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable Long id) {
        banners.delete(id);
        return ResponseEntity.ok(CommonResponseObject.success(CommonConstants.DELETED_MESSAGE, null));
    }
}
