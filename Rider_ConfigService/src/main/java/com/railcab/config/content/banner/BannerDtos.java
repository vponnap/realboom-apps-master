package com.railcab.config.content.banner;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response records of the banner API. */
public final class BannerDtos {

    private BannerDtos() {
    }

    /** Body (requestObject) of banner create and update (update replaces every field). */
    @Schema(description = "A banner shown in the apps.")
    public record BannerRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 500) String imageUrl,
            @Size(max = 500) String linkUrl,
            @Schema(description = "ALL (default), CUSTOMER, DRIVER ...") String audience,
            @Schema(description = "Empty means every city") String cityCode,
            @Schema(description = "Empty means every language") String language,
            @Schema(description = "ISO-8601 instant; empty means no start") String startsAt,
            @Schema(description = "ISO-8601 instant; empty means no end") String endsAt,
            Integer displayOrder,
            Boolean active) {
    }

    /** A banner as returned by the API. */
    public record BannerView(Long id, String title, String imageUrl, String linkUrl, String audience, String cityCode,
                             String language, Instant startsAt, Instant endsAt, int displayOrder, boolean active,
                             String createdBy, String updatedBy, Instant createdAt, Instant updatedAt) {

        static BannerView of(ConfigBanner b) {
            return new BannerView(b.getId(), b.getTitle(), b.getImageUrl(), b.getLinkUrl(), b.getAudience(),
                    b.getCityCode(), b.getLanguage(), b.getStartsAt(), b.getEndsAt(), b.getDisplayOrder(), b.isActive(),
                    b.getCreatedBy(), b.getUpdatedBy(), b.getCreatedAt(), b.getUpdatedAt());
        }
    }

    /** What the mobile apps receive: no audit fields. */
    public record PublicBanner(Long id, String title, String imageUrl, String linkUrl, int displayOrder) {

        static PublicBanner of(ConfigBanner b) {
            return new PublicBanner(b.getId(), b.getTitle(), b.getImageUrl(), b.getLinkUrl(), b.getDisplayOrder());
        }
    }
}
