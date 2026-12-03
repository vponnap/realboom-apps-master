package com.railcab.config.content.faq;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response records of the FAQ API. */
public final class FaqDtos {

    private FaqDtos() {
    }

    /** Body (requestObject) of FAQ create and update (update replaces every field). */
    @Schema(description = "A frequently asked question.")
    public record FaqRequest(
            @NotBlank @Size(max = 500) String question,
            @NotBlank @Size(max = 20000) String answer,
            @Schema(description = "ALL (default), CUSTOMER, DRIVER ...") String audience,
            @Schema(description = "Language tag, default en") String language,
            @Schema(description = "Empty means every city") String cityCode,
            Integer displayOrder,
            Boolean active) {
    }

    /** A FAQ as returned by the admin API. */
    public record FaqView(Long id, String question, String answer, String audience, String language, String cityCode,
                          int displayOrder, boolean active, String createdBy, String updatedBy, Instant createdAt,
                          Instant updatedAt) {

        static FaqView of(ConfigFaq f) {
            return new FaqView(f.getId(), f.getQuestion(), f.getAnswer(), f.getAudience(), f.getLanguage(), f.getCityCode(),
                    f.getDisplayOrder(), f.isActive(), f.getCreatedBy(), f.getUpdatedBy(), f.getCreatedAt(), f.getUpdatedAt());
        }
    }

    /** What the mobile apps receive. */
    public record PublicFaq(Long id, String question, String answer, int displayOrder) {

        static PublicFaq of(ConfigFaq f) {
            return new PublicFaq(f.getId(), f.getQuestion(), f.getAnswer(), f.getDisplayOrder());
        }
    }
}
