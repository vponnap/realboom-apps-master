package com.rider.admin.vehicle.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vehicle.model.Vehicle;
import com.rider.admin.vehicle.service.VehicleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;

    @PostMapping
    public ResponseEntity<ResponseObject> register(@RequestBody Vehicle vehicle,
                                                    @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vehicleService.register(vehicle, auth)));
    }

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(required = false) String search,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String vendorId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(
                vehicleService.findAll(search, parseStatus(status), vendorId, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.success(vehicleService.findById(id)));
    }

    @GetMapping("/maintenance-alerts")
    public ResponseEntity<ResponseObject> maintenanceAlerts(@RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(ResponseObject.success(vehicleService.getMaintenanceAlerts(days)));
    }

    @PostMapping("/{id}/verify")
    public ResponseEntity<ResponseObject> verify(@PathVariable String id,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vehicleService.verify(id, auth)));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<ResponseObject> activate(@PathVariable String id,
                                                    @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vehicleService.activate(id, auth)));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<ResponseObject> deactivate(@PathVariable String id,
                                                      @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(vehicleService.deactivate(id, auth)));
    }

    @PostMapping("/{id}/update-location")
    public ResponseEntity<ResponseObject> updateLocation(@PathVariable String id,
                                                          @RequestBody Map<String, Double> coords) {
        return ResponseEntity.ok(ResponseObject.success(
                vehicleService.updateLocation(id, coords.get("lat"), coords.get("lng"))));
    }

    private VehicleStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().replace('-', '_').toUpperCase();
        try {
            return VehicleStatus.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw riderException.badRequest("Invalid vehicle status: " + status);
        }
    }
}
