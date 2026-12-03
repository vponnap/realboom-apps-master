package com.rider.admin.ride.controller;



import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyJson;
import com.rider.admin.shared.money.MoneyDefaults;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Clock;
import com.rider.admin.ride.service.RideExportConstants;
import com.rider.admin.ride.service.RideService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import java.nio.charset.StandardCharsets;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/rides")
@RequiredArgsConstructor
public class RideController {

    private final RideService rideService;
    private final Clock legacyClock;

    @GetMapping
    public ResponseEntity<ResponseObject> list(
            @RequestParam(required = false) String driverId,
            @RequestParam(required = false, name = "driver_id") String driverIdSnake,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false, name = "user_id") String userIdSnake,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false, name = "vehicle_type") String vehicleTypeSnake,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(
                rideService.findAll(
                        firstNonBlank(driverId, driverIdSnake),
                        firstNonBlank(userId, userIdSnake),
                        status,
                        firstNonBlank(vehicleType, vehicleTypeSnake),
                        from,
                        to,
                        page,
                        size
                )));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String driverId,
            @RequestParam(required = false, name = "driver_id") String driverIdSnake,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false, name = "user_id") String userIdSnake,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false, name = "vehicle_type") String vehicleTypeSnake,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        String csv = rideService.exportCsv(firstNonBlank(driverId, driverIdSnake), firstNonBlank(userId, userIdSnake),
                status, firstNonBlank(vehicleType, vehicleTypeSnake), from, to);
        String filename = RideExportConstants.FILE_PREFIX + java.time.LocalDate.now(legacyClock)
                + RideExportConstants.FILE_EXTENSION;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(RideExportConstants.CSV_CONTENT_TYPE))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.success(rideService.findById(id)));
    }

    @PostMapping("/{id}/override-fare")
    public ResponseEntity<ResponseObject> overrideFare(@PathVariable String id,
                                                        @RequestBody Map<String, Object> body,
                                                        @AuthenticationPrincipal AuthContext auth) {
        Money newFare = amount(body.get("fare"));
        if (newFare == null) {
            throw riderException.badRequest("fare is required");
        }
        String reason = (String) body.get("reason");
        return ResponseEntity.ok(ResponseObject.success(rideService.overrideFare(id, newFare, reason, auth)));
    }

    @PostMapping("/{id}/cancellation-fee")
    public ResponseEntity<ResponseObject> overrideCancellationFee(@PathVariable String id,
                                                                  @Valid @RequestBody CancellationFeeRequest body,
                                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                rideService.overrideCancellationFee(id, body.fee(), body.reason(), auth)));
    }

    /** Body of the cancellation-fee override; the fee ({code, value}, or a legacy number) may be 0 to waive it. */
    public record CancellationFeeRequest(
            @NotNull Money fee,
            @NotBlank @Size(max = 500) String reason) {

        /** The fee is never negative. */
        @JsonIgnore
        @AssertTrue(message = "fee must not be negative")
        public boolean isFeeNotNegative() {
            return fee == null || fee.value().signum() >= 0;
        }
    }

    @PostMapping("/{id}/force-complete")
    public ResponseEntity<ResponseObject> forceComplete(@PathVariable String id,
                                                         @RequestBody Map<String, Object> body,
                                                         @AuthenticationPrincipal AuthContext auth) {
        Object rawFare = body.get("overrideFare");
        Money overrideFare = rawFare instanceof Number || rawFare instanceof Map<?, ?> ? amount(rawFare) : null;
        return ResponseEntity.ok(ResponseObject.success(
                rideService.forceComplete(id, (String) body.get("reason"), overrideFare, auth)));
    }

    /** A loosely typed body amount ({code, value} or a legacy number) as Money; a malformed one is a 400. */
    private static Money amount(Object raw) {
        try {
            return MoneyJson.fromBody(raw, MoneyDefaults.currency());
        } catch (IllegalArgumentException invalid) {
            throw riderException.badRequest(invalid.getMessage());
        }
    }

    @PostMapping("/{id}/reassign")
    public ResponseEntity<ResponseObject> reassign(@PathVariable String id,
                                                    @RequestBody Map<String, Object> body,
                                                    @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                rideService.reassign(id, (String) body.get("newDriverId"), (String) body.get("reason"), auth)));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ResponseObject> cancel(@PathVariable String id,
                                                  @RequestBody Map<String, Object> body,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                rideService.cancel(id, (String) body.get("reason"), auth)));
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second;
    }
}
