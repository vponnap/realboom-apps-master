package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.AlertService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.ADMIN_BASE;

/** Operational alerts of the organization and who is told about them. */
@RestController
@RequestMapping(ADMIN_BASE + "/alerts")
@Tag(name = "Alerts", description = "Low float, large postings, ledger mismatches; notified through the notification service")
public class AlertController {

    private final AlertService alerts;

    public AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    @Operation(summary = "Alerts of the organization", description = "Newest first. status = OPEN or ACKNOWLEDGED, or omit for all.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String status) {
        return CommonResponseObject.success(alerts.list(CurrentUser.requireUser(), status));
    }

    @Operation(summary = "Mark an alert as seen")
    @PutMapping("/{id}/acknowledgement")
    public CommonResponseObject acknowledge(@PathVariable String id) {
        return CommonResponseObject.success(alerts.acknowledge(CurrentUser.requireUser(), id));
    }

    @Operation(summary = "Alert settings of the organization")
    @GetMapping("/settings")
    public CommonResponseObject settings() {
        return CommonResponseObject.success(alerts.settings(CurrentUser.requireUser()));
    }

    @Operation(summary = "Change who is told and the amounts that raise an alert")
    @PutMapping("/settings")
    public CommonResponseObject saveSettings(@Valid @RequestBody WalletRequests.AlertSettingsRequest body) {
        return CommonResponseObject.success(alerts.saveSettings(CurrentUser.requireUser(), body.enabled(), body.recipients(),
                WireAmount.parse(body.lowFloatThreshold()), WireAmount.parse(body.largeTransferThreshold())));
    }
}
