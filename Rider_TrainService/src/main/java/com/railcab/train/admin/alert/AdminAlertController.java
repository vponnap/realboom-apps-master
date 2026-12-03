package com.railcab.train.admin.alert;

import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin alerts feed. */
@RestController
@RequestMapping("/api/v1/train/admin/alerts")
@Tag(name = "Admin train alerts", description = "Bookings, payments and refunds that need an operator.")
public class AdminAlertController {

    private final AdminAlertUseCase alerts;

    /** @param alerts the alerts use case */
    public AdminAlertController(AdminAlertUseCase alerts) {
        this.alerts = alerts;
    }

    /** Current alerts, critical first. */
    @Operation(summary = "List operational alerts")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list() {
        return ResponseEntity.ok(CommonResponseObject.success(alerts.alerts()));
    }
}
