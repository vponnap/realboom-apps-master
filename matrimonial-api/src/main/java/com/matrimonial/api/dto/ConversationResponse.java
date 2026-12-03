package com.matrimonial.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationResponse {
    private String id;
    private String otherProfileId;
    private String otherProfileFullName;

    /** The other party's main photo, so a conversation list can show a face rather than a
     *  placeholder. Only the id - the bytes still come from the gated photo endpoint, which
     *  decides blur-vs-full-res per viewer (both parties are a mutual match by the time a
     *  conversation exists, so in practice they see each other in full). */
    private String otherProfilePhotoId;
    private String lastMessagePreview;
    private Instant lastMessageAt;
    private Instant createdAt;
    private boolean otherProfileOnline;
}
