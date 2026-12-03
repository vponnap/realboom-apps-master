package com.rider.driverearningsservice.payout.controller;

import com.rider.driverearningsservice.payout.PayoutConstants;
import com.rider.driverearningsservice.payout.dto.DriverPayoutResponse;
import com.rider.driverearningsservice.payout.dto.ProcessPayoutRequest;
import com.rider.driverearningsservice.payout.service.DriverPayoutAdminService;
import com.rider.driverearningsservice.shared.constants.ApiPathConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff screen API for driver payout requests, scoped to the caller's organization. The gateway allows the list with
 * DRIVER_PAYOUT_LIST and the decision with DRIVER_PAYOUT_UPDATE (privilege.json).
 */
@RestController
@RequestMapping(ApiPathConstants.DRIVER_EARNINGS_API_BASE + "/admin/payouts")
@RequiredArgsConstructor
@Tag(name = "Driver payouts (staff)", description = "List driver payout requests and mark them sent to the bank or rejected.")
public class DriverPayoutAdminController {

    private final DriverPayoutAdminService payouts;

    @Operation(summary = "List payout requests", description = "Newest first; status PENDING, COMPLETED or REJECTED, or all when left out. "
            + "At most " + PayoutConstants.ADMIN_PAGE_MAX + " a page.")
    @GetMapping
    public Page<DriverPayoutResponse> list(@RequestParam(required = false) String status,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "" + PayoutConstants.ADMIN_PAGE_DEFAULT) int size) {
        return payouts.list(status, page, size);
    }

    @Operation(summary = "Mark a payout sent to the bank or rejected",
            description = "COMPLETED needs the bank's reference (utrNumber). REJECTED gives the amount back to the driver's Wallet earnings "
                    + "when Wallet payouts are on; rejecting again retries that. 409 when it was already processed.")
    @PutMapping("/{payoutId}/status")
    public DriverPayoutResponse process(@PathVariable String payoutId, @Valid @RequestBody ProcessPayoutRequest body) {
        return payouts.process(payoutId, body.status(), body.utrNumber(), body.note());
    }
}
