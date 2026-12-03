package com.rider.admin.support.model;

/** Side of the conversation a ticket message comes from, as a requester sees it. */
public enum MessageSender {
    /** The customer or driver who opened the ticket. */
    REQUESTER,
    /** Support staff. */
    SUPPORT
}
