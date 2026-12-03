package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.PartnerFloatUseCase;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.FLOAT_BASE;

/** The caller's own partner float. The gateway allows the call by WALLET_PARTNER_FLOAT_SELF_READ; identity comes from the token only. */
@RestController
@RequestMapping(FLOAT_BASE)
@Tag(name = "Partner float", description = "My prepaid float and credit limit")
public class PartnerFloatController {

    private final PartnerFloatUseCase floats;

    public PartnerFloatController(PartnerFloatUseCase floats) {
        this.floats = floats;
    }

    @Operation(summary = "My float: balance, credit limit, available, credit used, alert threshold, status")
    @GetMapping("/me")
    public CommonResponseObject me() {
        CallerIdentity caller = CurrentUser.requireUser();
        return CommonResponseObject.success(floats.summary(caller.tenantId(), caller.userId()));
    }
}
