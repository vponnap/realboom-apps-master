package com.railcab.train.admin.tdr;

import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin TDR list. */
@RestController
@RequestMapping("/api/v1/train/admin/tdr")
@Tag(name = "Admin train TDR", description = "Cancelled bookings awaiting refund.")
public class AdminTdrController {

    private final AdminTdrUseCase tdr;

    /** @param tdr the TDR use case */
    public AdminTdrController(AdminTdrUseCase tdr) {
        this.tdr = tdr;
    }

    /** TDR requests filed with IRCTC, newest first. */
    @Operation(summary = "List TDR filings")
    @GetMapping("/filings")
    public ResponseEntity<CommonResponseObject> filings(@RequestParam(required = false) String status,
                                                        @RequestParam(required = false) Integer page,
                                                        @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(tdr.filings(status, page == null ? 1 : page,
                pageSize == null ? 20 : pageSize)));
    }

    /** Cancelled bookings whose payment has not been refunded yet. */
    @Operation(summary = "List cancelled bookings pending refund")
    @GetMapping
    public ResponseEntity<CommonResponseObject> pending() {
        return ResponseEntity.ok(CommonResponseObject.success(tdr.pending()));
    }
}
