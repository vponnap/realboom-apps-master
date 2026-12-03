package com.railcab.train.admin.refund;

import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.admin.refund.dto.BookingSyncResult;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin refund list and manual refund / sync actions. The actor is always the authenticated admin. */
@RestController
@RequestMapping("/api/v1/train/admin/refunds")
@Tag(name = "Admin train refunds", description = "Refund list and manual refund actions.")
public class AdminRefundController {

    private final AdminRefundUseCase refunds;

    /** @param refunds the admin refund use case */
    public AdminRefundController(AdminRefundUseCase refunds) {
        this.refunds = refunds;
    }

    /** Refund list, optionally filtered by refund state or by the reconciliation flag. */
    @Operation(summary = "List refund candidates")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String refundStatus,
                                                     @RequestParam(required = false, defaultValue = "false") boolean flagged) {
        return ResponseEntity.ok(CommonResponseObject.success(refunds.list(refundStatus, flagged)));
    }

    /** Settles every refund that is still PROCESSING. */
    @Operation(summary = "Sync in-progress refunds",
            description = "Changes refund state, so it is a POST (Aditya used a GET with side effects).")
    @PostMapping("/sync")
    public ResponseEntity<CommonResponseObject> syncAll() {
        return ResponseEntity.ok(CommonResponseObject.success(refunds.syncAll(CurrentUser.requireId())));
    }

    /** Paid bookings that never got a PNR. */
    @Operation(summary = "List paid bookings without a ticket")
    @GetMapping("/stuck")
    public ResponseEntity<CommonResponseObject> stuck() {
        return ResponseEntity.ok(CommonResponseObject.success(refunds.stuck()));
    }

    /** Refunds the full payment of a booking that never got a ticket. */
    @Operation(summary = "Refund a booking with no ticket",
            description = "Idempotent: repeating the request never pays twice.")
    @PostMapping("/{id}")
    public ResponseEntity<CommonResponseObject> refundNoTicket(@PathVariable Long id) {
        return ResponseEntity.ok(CommonResponseObject.success("Refund processed",
                refunds.refundNoTicket(id, CurrentUser.requireId())));
    }

    /** Refunds what IRCTC's cancellation response says is owed and not yet refunded. */
    @Operation(summary = "Refund a cancelled ticket",
            description = "Refunds the cancellation refund minus anything already refunded.")
    @PostMapping("/{id}/cancellation-refund")
    public ResponseEntity<CommonResponseObject> refundCancellation(@PathVariable Long id) {
        return ResponseEntity.ok(CommonResponseObject.success("Cancellation refund processed",
                refunds.refundCancellation(id, CurrentUser.requireId())));
    }

    /** Re-checks the booking with IRCTC and settles an in-progress refund. */
    @Operation(summary = "Re-check a booking with IRCTC")
    @PostMapping("/{id}/sync")
    public ResponseEntity<CommonResponseObject> sync(@PathVariable Long id) {
        BookingSyncResult result = refunds.sync(id, CurrentUser.requireId());
        return ResponseEntity.ok(CommonResponseObject.success(result.message(), result.booking()));
    }
}
