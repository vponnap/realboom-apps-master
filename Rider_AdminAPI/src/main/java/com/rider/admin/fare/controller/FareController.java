package com.rider.admin.fare.controller;

import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.fare.service.FareService;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/fare")
@RequiredArgsConstructor
public class FareController {

    private final FareService fareService;

    @GetMapping("/config")
    public ResponseEntity<ResponseObject> getConfig() {
        return ResponseEntity.ok(ResponseObject.success(fareService.getActiveConfig()));
    }

    @PostMapping("/config")
    public ResponseEntity<ResponseObject> updateConfig(@RequestBody FareConfig config,
                                                        @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(fareService.updateConfig(config, auth)));
    }

    @PostMapping("/calculate")
    public ResponseEntity<ResponseObject> calculate(@RequestBody Map<String, Object> body) {
        String vehicleType = String.valueOf(body.getOrDefault("vehicleType", body.getOrDefault("vehicle_type", "")));
        double distanceKm = number(body, "distanceKm", "distance_km", "distance");
        double durationMinutes = number(body, "durationMinutes", "duration_minutes", "rideMinutes", "ride_minutes", "duration");
        double surgeMultiplier = body.containsKey("surgeMultiplier") || body.containsKey("surge_multiplier")
                ? number(body, "surgeMultiplier", "surge_multiplier")
                : 1.0;
        return ResponseEntity.ok(ResponseObject.success(
                fareService.calculateFare(vehicleType, distanceKm, durationMinutes, surgeMultiplier)));
    }

    private double number(Map<String, Object> body, String... keys) {
        for (String key : keys) {
            Object value = body.get(key);
            if (value instanceof Number number) {
                return number.doubleValue();
            }
            if (value instanceof String text && !text.isBlank()) {
                return Double.parseDouble(text);
            }
        }
        return 0.0;
    }
}
