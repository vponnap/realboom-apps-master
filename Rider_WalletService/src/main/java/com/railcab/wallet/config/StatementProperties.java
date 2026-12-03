package com.railcab.wallet.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Settings of the account statements ({@code railcab.wallet.statement.*}).
 *
 * @param zone           time zone whose calendar months bound a statement (entries stay stored in UTC); default Asia/Kolkata
 * @param maxPageSize    largest page of statement lines a caller may ask for (default 200)
 * @param maxExportLines most lines one CSV or PDF export may hold; a bigger month is refused with 413 (default 20000)
 * @param title          heading of exports (the organization or product name)
 */
@Validated
@ConfigurationProperties(prefix = "railcab.wallet.statement")
public record StatementProperties(String zone, @Positive Integer maxPageSize, @Positive Integer maxExportLines,
                                  @NotBlank String title) {

    /** Default time zone of the calendar months. */
    public static final String DEFAULT_ZONE = "Asia/Kolkata";
    /** Default page size cap. */
    public static final int DEFAULT_MAX_PAGE_SIZE = 200;
    /** Default export cap. */
    public static final int DEFAULT_MAX_EXPORT_LINES = 20_000;
    /** Default export heading. */
    public static final String DEFAULT_TITLE = "RealBoom Wallet";

    /** Applies defaults and fails fast on an unknown zone. */
    public StatementProperties {
        zone = zone == null || zone.isBlank() ? DEFAULT_ZONE : zone.trim();
        try {
            ZoneId.of(zone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("railcab.wallet.statement.zone is not a time zone: " + zone, e);
        }
        maxPageSize = maxPageSize == null ? DEFAULT_MAX_PAGE_SIZE : maxPageSize;
        maxExportLines = maxExportLines == null ? DEFAULT_MAX_EXPORT_LINES : maxExportLines;
        title = title == null || title.isBlank() ? DEFAULT_TITLE : title.trim();
    }

    /** @return the zone of the calendar months */
    public ZoneId zoneId() {
        return ZoneId.of(zone);
    }
}
