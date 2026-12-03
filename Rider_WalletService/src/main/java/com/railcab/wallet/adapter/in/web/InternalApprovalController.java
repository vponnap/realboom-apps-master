package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.ApprovalUseCase;
import com.railcab.wallet.common.CommonResponseObject;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/** Called by the approval process (Workflow) after a change request is approved; never routed through the public gateway. */
@RestController
@RequestMapping(INTERNAL_BASE + "/change-requests")
@Tag(name = "Approvals (internal)", description = "Applies an approved money movement")
public class InternalApprovalController {

    private final ApprovalUseCase approvals;

    public InternalApprovalController(ApprovalUseCase approvals) {
        this.approvals = approvals;
    }

    @Operation(summary = "Post an approved money movement",
            description = "200 posted (or already posted). 409 the request is not one this wallet created, or the posting is refused (not retried). Anything else is retried by the approval process.")
    @PostMapping(value = "/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> apply(@RequestBody String body) {
        try {
            approvals.apply(body);
            return ResponseEntity.ok(CommonResponseObject.success("applied"));
        } catch (WalletDomainException e) {
            // A dependency being down is temporary: 503 makes the approval process retry; only a real refusal is a 409.
            HttpStatus status = e.errorCode() == WalletErrorCode.DOWNSTREAM_UNAVAILABLE ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CONFLICT;
            return ResponseEntity.status(status).body(CommonResponseObject.failure(e.getMessage(), e.errorCode().name(), java.time.Instant.now()));
        }
    }
}
