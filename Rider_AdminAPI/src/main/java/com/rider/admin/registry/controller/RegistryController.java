package com.rider.admin.registry.controller;

import com.rider.admin.registry.service.RegistryAdminService;
import com.rider.admin.shared.dto.ResponseObject;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service registry overview for the admin console. Reached as {@code /api/admin/registry/apps}
 * (the gateway maps that onto {@code /api/v1/admin/registry/apps}).
 */
@RestController
@RequestMapping("/api/v1/admin/registry")
@RequiredArgsConstructor
public class RegistryController {

    private final RegistryAdminService registryAdminService;

    @GetMapping("/apps")
    public ResponseEntity<ResponseObject> apps() {
        return ResponseEntity.ok(ResponseObject.success(registryAdminService.applications()));
    }
}
