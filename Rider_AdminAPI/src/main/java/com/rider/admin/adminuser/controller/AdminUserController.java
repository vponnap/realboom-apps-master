package com.rider.admin.adminuser.controller;

import com.rider.admin.adminuser.dto.AdminUserUpsertRequest;
import com.rider.admin.adminuser.service.AdminUserProxyService;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/admin-users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserProxyService adminUserProxyService;

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(adminUserProxyService.list(page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.success(adminUserProxyService.get(id)));
    }

    @PostMapping
    public ResponseEntity<ResponseObject> create(@RequestBody AdminUserUpsertRequest body,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(adminUserProxyService.create(body, auth)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ResponseObject> update(@PathVariable String id,
                                                  @RequestBody AdminUserUpsertRequest body,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(adminUserProxyService.update(id, body, auth)));
    }

    @PostMapping("/{id}/toggle-status")
    public ResponseEntity<ResponseObject> toggleStatus(@PathVariable String id,
                                                         @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(adminUserProxyService.toggleStatus(id, auth)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ResponseObject> delete(@PathVariable String id,
                                                  @AuthenticationPrincipal AuthContext auth) {
        adminUserProxyService.delete(id, auth);
        return ResponseEntity.ok(ResponseObject.success(null));
    }
}
