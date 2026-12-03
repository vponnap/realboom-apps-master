package com.railcab.train.reportjob;

import java.util.Locale;
import java.util.Optional;

/** Output formats of a report job. */
public enum ReportJobFormat {
    /** RFC 4180 CSV. */
    CSV("text/csv; charset=utf-8", "csv"),
    /** The same JSON the synchronous endpoint returns. */
    JSON("application/json", "json");

    private final String contentType;
    private final String extension;

    ReportJobFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    /** @return the media type of the stored result */
    public String contentType() {
        return contentType;
    }

    /** @return the file extension, without a dot */
    public String extension() {
        return extension;
    }

    /**
     * @param value client text, case-insensitive; null or blank means CSV
     * @return the format, or empty when unknown
     */
    public static Optional<ReportJobFormat> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of(CSV);
        }
        String normalised = value.trim().toUpperCase(Locale.ROOT);
        for (ReportJobFormat format : values()) {
            if (format.name().equals(normalised)) {
                return Optional.of(format);
            }
        }
        return Optional.empty();
    }
}
