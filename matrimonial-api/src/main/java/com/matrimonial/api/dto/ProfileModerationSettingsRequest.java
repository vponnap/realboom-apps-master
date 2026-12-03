package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Kept separate from AccountLimitsRequest because this is a moderation policy decision, not a
 * numeric limit - turning it on means unvetted profiles reach customers' search results
 * immediately, and that deserves its own deliberate call rather than riding along with a
 * photo-size change.
 */
@Data
public class ProfileModerationSettingsRequest {

    @NotNull
    private Boolean autoApproveProfiles;
}
