package com.railcab.config.content.appversion;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response records of the app-version API. */
public final class AppVersionDtos {

    private AppVersionDtos() {
    }

    /** Body (requestObject) of app-version create and update (update replaces every field). */
    @Schema(description = "Minimum and latest version of an app on one platform.")
    public record AppVersionRequest(
            @NotBlank @Schema(example = "CUSTOMER") String app,
            @NotBlank @Schema(example = "ANDROID") String platform,
            @NotBlank @Schema(example = "2.0.0") String minVersion,
            @NotBlank @Schema(example = "2.4.1") String latestVersion,
            Boolean forceUpdate,
            @Size(max = 500) String message,
            @Schema(description = "Empty means every city") String cityCode,
            Boolean active) {
    }

    /** A row as returned by the admin API. */
    public record AppVersionView(Long id, String app, String platform, String minVersion, String latestVersion,
                                 boolean forceUpdate, String message, String cityCode, boolean active, String createdBy,
                                 String updatedBy, Instant createdAt, Instant updatedAt) {

        static AppVersionView of(ConfigAppVersion v) {
            return new AppVersionView(v.getId(), v.getApp(), v.getPlatform(), v.getMinVersion(), v.getLatestVersion(),
                    v.isForceUpdate(), v.getMessage(), v.getCityCode(), v.isActive(), v.getCreatedBy(), v.getUpdatedBy(),
                    v.getCreatedAt(), v.getUpdatedAt());
        }
    }

    /**
     * What the mobile apps receive. {@code forceUpdate} is computed against {@code current} when it was given:
     * true when current is below minVersion, or when the row forces updates and current is below latestVersion.
     * {@code updateAvailable} is true when current is below latestVersion (null without current).
     */
    public record PublicAppVersion(String app, String platform, String minVersion, String latestVersion,
                                   boolean forceUpdate, Boolean updateAvailable, String message) {
    }
}
