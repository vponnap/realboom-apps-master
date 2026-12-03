package com.railcab.wallet.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.wallet.application.readiness.ReadinessCheck;
import com.railcab.wallet.application.readiness.ReadinessReport;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/**
 * Wire shape of the readiness facts (docs/APPLICATION_READINESS.md), the {@code responseObject} of
 * {@code GET /api/v1/wallet/internal/readiness}. Facts only: no severity, phase or order.
 *
 * @param service         always {@code wallet}
 * @param applicationCode the application asked about
 * @param tenantId        the organization asked about
 * @param evaluatedAt     ISO-8601 UTC instant the facts were read
 * @param checks          one entry per wallet check
 */
@Schema(description = "The wallet's readiness facts for one application and one organization.")
public record ReadinessResponse(
        @Schema(example = "wallet") String service,
        @Schema(example = "PASUPU_KUMKUMA_MATRIMONY_APP") String applicationCode,
        @Schema(example = "default") String tenantId,
        @Schema(example = "2026-10-26T10:15:30Z") String evaluatedAt,
        List<Check> checks) {

    /**
     * One check.
     *
     * @param id         stable check id
     * @param status     PASS, FAIL, WARN, UNKNOWN or NOT_APPLICABLE
     * @param messageKey Rider_Web translation key
     * @param params     string parameters of the message
     * @param fixPath    Rider_Web route that fixes it (absent for PASS and NOT_APPLICABLE)
     */
    @Schema(description = "One readiness fact.")
    public record Check(
            @Schema(example = "WALLET_APP_REGISTERED") String id,
            @Schema(example = "PASS") String status,
            @Schema(example = "readiness.wallet.appRegistered.pass") String messageKey,
            Map<String, String> params,
            @JsonInclude(JsonInclude.Include.NON_NULL)
            @Schema(example = "/wallet/admin/treasury?application=PASUPU_KUMKUMA_MATRIMONY_APP") String fixPath) {
    }

    /** @return the wire shape of a report */
    public static ReadinessResponse from(ReadinessReport report) {
        return new ReadinessResponse(report.service(), report.applicationCode(), report.tenantId(),
                report.evaluatedAt().toString(), report.checks().stream().map(ReadinessResponse::check).toList());
    }

    private static Check check(ReadinessCheck c) {
        return new Check(c.id(), c.status().name(), c.messageKey(), c.params(), c.fixPath());
    }
}
