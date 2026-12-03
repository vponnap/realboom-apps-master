package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

/** Mirrors PhotoUploadResponse: the new ref, so the client can re-key its image cache without re-fetching /account/me. */
@Data
@Builder
public class AvatarUploadResponse {
    private String avatarFileId;
}
