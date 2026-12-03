package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SendMessageRequest {

    @NotBlank(message = "{validation.receiverProfileId.notBlank}")
    private String receiverProfileId;

    /**
     * Optional once a message can be an attachment on its own - a photo sent without a
     * caption is still a message. MessagingService rejects the both-empty case, which bean
     * validation cannot express across two fields.
     */
    @Size(max = 2000, message = "{validation.messageRequest.content.size}")
    private String content;

    /** From POST /api/v1/matrimony/messages/attachments. Null for a plain text message. */
    private String attachmentFileRef;

    /** Display name for the attachment, echoed back from the upload response. */
    @Size(max = 255)
    private String attachmentFileName;

    /**
     * Client-generated id, echoed back on the saved message and on any error.
     *
     * A STOMP SEND has no reply, so without this the sender cannot tell which of
     * several in-flight messages an async error on /user/queue/errors refers to,
     * nor match the server's echo to the copy it rendered optimistically.
     * Ignored by the REST path, which answers on the same call.
     */
    @Size(max = 64)
    private String clientMessageId;
}
