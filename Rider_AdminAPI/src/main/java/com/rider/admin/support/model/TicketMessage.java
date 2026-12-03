package com.rider.admin.support.model;

import lombok.Data;

import java.time.Instant;
import java.util.List;

/** One message of a support ticket's thread (embedded in the ticket document). */
@Data
public class TicketMessage {
    /** Stable id of the message; null on messages stored before ids were kept (the API then derives one). */
    private String id;
    private String senderId;
    private String senderType; // ADMIN, USER, DRIVER, VENDOR, CUSTOMER
    /** Side of the conversation; null on old messages (derived from {@link #senderType}). */
    private MessageSender sender;
    private String senderName;
    private String messageText;
    private List<String> attachmentUrls;
    /** Staff-only note: never shown to the requester and does not notify anyone. */
    private boolean internal;
    private Instant sentAt = Instant.now();
}
