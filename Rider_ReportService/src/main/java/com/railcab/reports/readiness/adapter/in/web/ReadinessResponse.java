package com.railcab.reports.readiness.adapter.in.web;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.reports.readiness.domain.ReadinessCheck;
import com.railcab.reports.readiness.domain.ReadinessReport;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Wire shape of the readiness facts (docs/APPLICATION_READINESS.md), the {@code responseObject} of
 * {@code GET /api/v1/reports/internal/readiness}. Facts only: no severity, phase or order.
 *
 * @param service         always {@code reports}
 * @param applicationCode the application asked about
 * @param tenantId        the organization asked about
 * @param evaluatedAt     ISO-8601 UTC instant the facts were read
 * @param checks          one entry per reports check
 */
@Schema(description = "The reports module's readiness facts for one application and one organization.")
public record ReadinessResponse(
        @Schema(example = "reports") String service,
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
            @Schema(example = "REPORTS_TEMPLATE_EXISTS") String id,
            @Schema(example = "FAIL") String status,
            @Schema(example = "readiness.reports.templateExists.fail") String messageKey,
            Map<String, String> params,
            @JsonInclude(JsonInclude.Include.NON_NULL)
            @Schema(example = "/reports/csearch/REPORTS_TEMPLATE?application=PASUPU_KUMKUMA_MATRIMONY_APP")
            String fixPath) {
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
