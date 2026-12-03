package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.DisputeService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/** Disputes about postings and balances: one administrator raises, another resolves. */
@RestController
@RequestMapping(ADMIN_BASE + "/disputes")
@Tag(name = "Disputes", description = "Raise and resolve disputes: reject, reverse the posting, or write off lost cash")
public class DisputeController {

    private final DisputeService disputes;

    public DisputeController(DisputeService disputes) {
        this.disputes = disputes;
    }

    @Operation(summary = "Disputes of the organization", description = "Newest first. status = OPEN or RESOLVED, or omit for all.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String status) {
        return CommonResponseObject.success(disputes.list(CurrentUser.requireUser(), status));
    }

    @Operation(summary = "Raise a dispute", description = "Requires Idempotency-Key. Name the posting, the person, or both.")
    @RequiresIdempotencyKey
    @PostMapping
    public CommonResponseObject raise(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                      @Valid @RequestBody WalletRequests.DisputeRequest body) {
        return CommonResponseObject.success(disputes.raise(CurrentUser.requireUser(), key, body.journalId(), body.subjectUserId(),
                WireAmount.parse(body.amount()), body.reason()));
    }

    @Operation(summary = "Resolve a dispute", description = "REJECTED moves no money. REVERSED reverses the posting. WRITTEN_OFF removes cash a staff member held. A different administrator than the one who raised it must do the last two.")
    @PostMapping("/{id}/resolution")
    public CommonResponseObject resolve(@PathVariable String id, @Valid @RequestBody WalletRequests.DisputeResolutionRequest body) {
        return CommonResponseObject.success(disputes.resolve(CurrentUser.requireUser(), id, body.outcome(), body.note(), body.appCode(), WireAmount.parse(body.amount())));
    }
}
