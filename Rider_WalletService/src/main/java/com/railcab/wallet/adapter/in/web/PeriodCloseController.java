package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.PeriodCloseService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.ADMIN_BASE;

/** Closing the books of the organization up to a day. */
@RestController
@RequestMapping(ADMIN_BASE + "/period-closes")
@Tag(name = "Period close", description = "Freeze a finished period; its postings can no longer be reversed")
public class PeriodCloseController {

    private final PeriodCloseService periods;

    public PeriodCloseController(PeriodCloseService periods) {
        this.periods = periods;
    }

    @Operation(summary = "Closed periods of the organization", description = "Newest first, each with what was posted in it.")
    @GetMapping
    public CommonResponseObject list() {
        return CommonResponseObject.success(periods.list(CurrentUser.requireUser()));
    }

    @Operation(summary = "Close the books up to a day", description = "The day must be over, after the last closed day, and the latest ledger check must not be failing.")
    @PostMapping
    public CommonResponseObject close(@Valid @RequestBody WalletRequests.PeriodCloseRequest body) {
        return CommonResponseObject.success(periods.close(CurrentUser.requireUser(), body.periodEnd(), body.note()));
    }
}
