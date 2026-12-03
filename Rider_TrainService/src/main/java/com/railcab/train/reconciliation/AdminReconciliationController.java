package com.railcab.train.reconciliation;

import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin view and control of train reconciliation. Authorization is privilege-based and enforced at the API
 * gateway; this controller only needs the caller's id for the audit trail.
 */
@RestController
@RequestMapping("/api/v1/train/admin/reconciliation")
@Tag(name = "Train reconciliation (admin)", description = "Inspect and control the IRCTC reconciliation job.")
public class AdminReconciliationController {

    private final ReconciliationUseCase service;

    /**
     * Creates the controller.
     *
     * @param service the use case
     */
    public AdminReconciliationController(ReconciliationUseCase service) {
        this.service = service;
    }

    @Operation(summary = "Job status", description = "State of the reconciliation job on this instance.")
    @GetMapping("/status")
    public ResponseEntity<CommonResponseObject> status() {
        return ResponseEntity.ok(CommonResponseObject.success(service.status()));
    }

    @Operation(summary = "Resume the job", description = "Clears the pause flag on this instance. The flag is per instance and lost on restart.")
    @PostMapping("/start")
    public ResponseEntity<CommonResponseObject> start() {
        CurrentUser.requireId();
        return ResponseEntity.ok(CommonResponseObject.success(service.start()));
    }

    @Operation(summary = "Pause the job", description = "Pauses the job on this instance. The flag is per instance and lost on restart.")
    @PostMapping("/stop")
    public ResponseEntity<CommonResponseObject> stop() {
        CurrentUser.requireId();
        return ResponseEntity.ok(CommonResponseObject.success(service.stop()));
    }

    @Operation(summary = "Paid bookings awaiting IRCTC", description = "Paid bookings still without an IRCTC outcome.")
    @GetMapping("/pending")
    public ResponseEntity<CommonResponseObject> pending() {
        return ResponseEntity.ok(CommonResponseObject.success(service.pending()));
    }

    @Operation(summary = "Reconciliation queue", description = "Bookings in an IRCTC status ordered by next check time.")
    @GetMapping("/queue")
    public ResponseEntity<CommonResponseObject> queue(
            @Parameter(description = "IRCTC status to list") @RequestParam(defaultValue = "PENDING") String status,
            @Parameter(description = "Zero-based page") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, max 200") @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(CommonResponseObject.success(service.queue(status, page, size)));
    }

    @Operation(summary = "Unverified payments",
            description = "Payment orders older than the threshold that the client never verified. Check them in the Razorpay dashboard.")
    @GetMapping("/unverified-payments")
    public ResponseEntity<CommonResponseObject> unverifiedPayments() {
        return ResponseEntity.ok(CommonResponseObject.success(service.unverifiedPayments()));
    }

    @Operation(summary = "Reconcile one booking now", description = "Asks IRCTC about the booking immediately. Also works on bookings in MANUAL_REVIEW.")
    @PostMapping("/{bookingId}/retry")
    public ResponseEntity<CommonResponseObject> retry(@Parameter(description = "Booking id") @PathVariable Long bookingId) {
        return ResponseEntity.ok(CommonResponseObject.success(service.retry(bookingId, CurrentUser.requireId())));
    }
}
