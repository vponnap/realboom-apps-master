package com.railcab.reports.htmltemplate.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Limits and defaults of HTML report templates ({@code railcab.reports.html-template.*}). Every value has a safe
 * default; operators may tune them per environment.
 *
 * @param maxBodyBytes          largest template body accepted, in UTF-8 bytes (default 256 KB)
 * @param maxDataUriBytes       largest decoded {@code data:} image inside a template or a report value (default 512 KB)
 * @param maxRows               most data rows one HTML-template PDF renders; a larger report fails with a clear message
 *                              (default 5000)
 * @param maxPreviewRows        most sample rows a preview request may send (default 200)
 * @param maxPages              most pages one PDF may have (default 500)
 * @param renderTimeout         longest a single render may take before the request is answered with an error (default 60s)
 * @param maxConcurrentRenders  renders that may run at the same time on one instance (default 2)
 * @param renderQueueCapacity   renders that may wait for a free slot; more are refused as busy (default 8)
 * @param defaultTimeZone       zone for {@code generatedAt} when neither the template nor the report names one
 *                              (default Asia/Kolkata, the zone the service already reports in)
 */
@Validated
@ConfigurationProperties(prefix = "railcab.reports.html-template")
public record HtmlTemplateProperties(
        @Min(1024) @DefaultValue("262144") int maxBodyBytes,
        @Min(1024) @DefaultValue("524288") int maxDataUriBytes,
        @Min(1) @DefaultValue("5000") int maxRows,
        @Min(1) @DefaultValue("200") int maxPreviewRows,
        @Min(1) @DefaultValue("500") int maxPages,
        @NotNull @DefaultValue("60s") Duration renderTimeout,
        @Min(1) @DefaultValue("2") int maxConcurrentRenders,
        @Min(0) @DefaultValue("8") int renderQueueCapacity,
        @NotBlank @DefaultValue("Asia/Kolkata") String defaultTimeZone) {
}
