package com.rider.admin.vendor.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.enums.VendorStatus;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vendor.service.VendorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/vendors")
@RequiredArgsConstructor
public class VendorController {

    private final VendorService vendorService;

    @GetMapping("/pending-approval")
    public ResponseEntity<ResponseObject> getPending(@RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.findPendingApproval(page, size)));
    }

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(required = false) VendorStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.findAll(status, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.findById(id)));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ResponseObject> approve(@PathVariable String id,
                                                   @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.approve(id, auth)));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ResponseObject> reject(@PathVariable String id,
                                                  @RequestBody Map<String, String> body,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.reject(id, body.get("reason"), auth)));
    }

    @PostMapping("/{id}/suspend")
    public ResponseEntity<ResponseObject> suspend(@PathVariable String id,
                                                   @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.suspend(id, auth)));
    }
}
