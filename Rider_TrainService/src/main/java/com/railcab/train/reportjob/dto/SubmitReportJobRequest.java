package com.railcab.train.reportjob.dto;

import com.railcab.train.reportjob.ReportJobConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Body of "submit a report job". Property names follow the existing report query parameters.
 *
 * @param kind      {@code tdr}, {@code performance} or {@code class_distribution}
 * @param format    {@code csv} (default) or {@code json}
 * @param from_date first day, yyyy-MM-dd; default 30 days before {@code to_date}
 * @param to_date   last day, yyyy-MM-dd; default today (UTC)
 * @param grouping  {@code daily} or {@code monthly} (default)
 */
public record SubmitReportJobRequest(
        @NotBlank String kind,
        String format,
        @Pattern(regexp = ReportJobConstants.DATE_PATTERN) String from_date,
        @Pattern(regexp = ReportJobConstants.DATE_PATTERN) String to_date,
        @Pattern(regexp = ReportJobConstants.GROUPING_PATTERN) String grouping) {
}
