package com.railcab.reports.htmltemplate.domain;

import java.time.Duration;

/**
 * The limits the application layer enforces (built from {@code HtmlTemplateProperties} by the configuration, so inner
 * layers never read configuration types).
 *
 * @param maxBodyBytes    largest template body, UTF-8 bytes
 * @param maxDataUriBytes largest decoded data: image
 * @param maxRows         most rows per PDF
 * @param maxPreviewRows  most sample rows per preview
 * @param maxPages        most pages per PDF
 * @param renderTimeout   longest render
 * @param defaultTimeZone zone for generatedAt when nothing else names one
 */
public record HtmlTemplateLimits(int maxBodyBytes, int maxDataUriBytes, int maxRows, int maxPreviewRows, int maxPages,
        Duration renderTimeout, String defaultTimeZone) {
}
