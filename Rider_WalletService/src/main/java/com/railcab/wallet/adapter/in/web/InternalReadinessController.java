package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.ReadinessResponse;
import com.railcab.wallet.application.Inputs;
import com.railcab.wallet.application.readiness.WalletReadinessService;
import com.railcab.wallet.common.CommonResponseObject;
import com.railcab.wallet.config.security.SecurityConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Pattern;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Application-readiness facts for Rider_UAM's readiness combiner ({@code GET /api/v1/wallet/internal/readiness}).
 * Service token only (the internal security chain), never routed by the gateway, read-only. The organization comes from
 * the {@code tenantId} parameter: the caller is a trusted internal service asking about a given organization.
 */
@RestController
@RequestMapping(INTERNAL_BASE)
@Tag(name = "Readiness (internal)", description = "Wallet configuration facts per application and organization")
public class InternalReadinessController {

    private static final Pattern TENANT_ID = Pattern.compile(SecurityConstants.TENANT_ID_PATTERN);

    private final WalletReadinessService readiness;

    public InternalReadinessController(WalletReadinessService readiness) {
        this.readiness = readiness;
    }

    @Operation(summary = "Wallet readiness facts for one application and one organization",
            description = "Never fails for a missing configuration (that is a FAIL check); a fact that could not be read "
                    + "is UNKNOWN; an application code outside the catalogue is NOT_APPLICABLE for every check. "
                    + "400 VALIDATION_ERROR when applicationCode or tenantId is blank or malformed.")
    @GetMapping(READINESS_PATH)
    public CommonResponseObject readiness(
            @Parameter(description = "Rider_UAM application code", example = "PASUPU_KUMKUMA_MATRIMONY_APP")
            @RequestParam(name = READINESS_APPLICATION_PARAM, required = false) String applicationCode,
            @Parameter(description = "Organization id", example = "default")
            @RequestParam(name = READINESS_TENANT_PARAM, required = false) String tenantId) {
        String code = Inputs.required(applicationCode, READINESS_APPLICATION_PARAM);
        String tenant = Inputs.required(tenantId, READINESS_TENANT_PARAM);
        if (code.length() > MAX_READINESS_CODE) {
            throw Inputs.invalid(READINESS_APPLICATION_PARAM + " is too long");
        }
        if (!TENANT_ID.matcher(tenant).matches()) {
            throw Inputs.invalid(READINESS_TENANT_PARAM + " is not a valid organization id");
        }
        return CommonResponseObject.success(ReadinessResponse.from(readiness.evaluate(code, tenant)));
    }
}
