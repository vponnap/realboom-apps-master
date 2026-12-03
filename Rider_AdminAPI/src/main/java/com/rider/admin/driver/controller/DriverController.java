package com.rider.admin.driver.controller;

import com.rider.admin.driver.service.DriverService;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/drivers")
@RequiredArgsConstructor
public class DriverController {

    private final DriverService driverService;

    @GetMapping("/pending")
    public ResponseEntity<ResponseObject> getPending(@RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(required = false) String vendorId,
                                                      @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(driverService.findPending(vendorId, page, size)));
    }

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(required = false) String search,
                                                @RequestParam(required = false) DriverStatus status,
                                                @RequestParam(required = false) String vendorId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(driverService.findAll(search, status, vendorId, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id, @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(driverService.findById(id, auth.getUserId())));
    }

    @PostMapping("/onboarding/send-otp")
    public ResponseEntity<ResponseObject> sendOnboardingOtp(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ResponseObject.success(driverService.sendOnboardingOtp(body.get("phone"))));
    }

    @PostMapping("/onboarding/verify-otp")
    public ResponseEntity<ResponseObject> verifyOnboardingOtp(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ResponseObject.success(driverService.verifyOnboardingOtp(body.get("phone"), body.get("otp"))));
    }

    @PostMapping("/onboarding/register")
    public ResponseEntity<ResponseObject> registerOnboardingDriver(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResponseObject.success(driverService.registerOnboardingDriver(body)));
    }

    @GetMapping("/onboarding/status")
    public ResponseEntity<ResponseObject> getOnboardingStatus(@RequestParam("driver_id") String driverId) {
        return ResponseEntity.ok(ResponseObject.success(driverService.getOnboardingStatus(driverId)));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ResponseObject> approve(@PathVariable String id, @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(driverService.approve(id, auth)));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ResponseObject> reject(@PathVariable String id,
                                                  @RequestBody Map<String, String> body,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(driverService.reject(id, body.get("reason"), auth)));
    }

    @PostMapping("/{id}/suspend")
    public ResponseEntity<ResponseObject> suspend(@PathVariable String id,
                                                   @RequestBody Map<String, String> body,
                                                   @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(driverService.suspend(id, body.get("reason"), auth)));
    }

    @PostMapping("/{id}/reactivate")
    public ResponseEntity<ResponseObject> reactivate(@PathVariable String id, @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(driverService.reactivate(id, auth)));
    }

    @PostMapping("/{id}/bgv-clear")
    public ResponseEntity<ResponseObject> bgvClear(@PathVariable String id, @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(driverService.clearBgv(id, auth)));
    }
}
