package com.rider.admin.support;

/**
 * Fixed values of the customer and driver help desk ({@code /api/v1/helpdesk/tickets}): the self-service side of the
 * support tickets this service owns (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md, section 7.5).
 */
public final class HelpdeskConstants {

    private HelpdeskConstants() {
    }

    /** Base path of the self-service ticket API (served as is; the gateway forwards it unchanged). */
    public static final String TICKETS_PATH = "/api/v1/helpdesk/tickets";
    /** Every self-service path, for the security chain. */
    public static final String HELPDESK_PATTERN = "/api/v1/helpdesk/**";

    /** Page size used when the caller asks for none. */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** Largest page a requester may ask for; bigger requests are capped to it. */
    public static final int MAX_PAGE_SIZE = 50;

    /** Longest subject accepted. */
    public static final int MAX_SUBJECT_LENGTH = 200;
    /** Longest message body accepted (the first message and every reply). */
    public static final int MAX_MESSAGE_LENGTH = 2000;
    /** Longest ride id accepted. */
    public static final int MAX_RIDE_ID_LENGTH = 64;
    /** Accepted categories, as a validation pattern (kept in step with {@code TicketCategory}). */
    public static final String CATEGORY_PATTERN = "RIDE|PAYMENT|ACCOUNT|SAFETY|OTHER";

    /** Prefix of a ticket's human-readable reference. */
    public static final String TICKET_REFERENCE_PREFIX = "TKT-";
    /** Number of random characters after the prefix. */
    public static final int TICKET_REFERENCE_LENGTH = 8;

    /** Error code of a reply to a closed ticket (409). */
    public static final String TICKET_CLOSED = "TICKET_CLOSED";
    /** Error code of a caller that is neither a customer nor a driver, or has no organization (403). */
    public static final String REQUESTER_NOT_ALLOWED = "HELPDESK_REQUESTER_NOT_ALLOWED";
    /** Resource name in the 404 message (the same for a missing ticket and for someone else's). */
    public static final String TICKET_RESOURCE = "Support ticket";

    /** Role claim value of a customer. */
    public static final String CUSTOMER_ROLE = "CUSTOMER";
    /** Role claim value of a driver. */
    public static final String DRIVER_ROLE = "DRIVER";

    /** Sender type stored on staff messages (the value the staff screen already uses). */
    public static final String STAFF_SENDER_TYPE = "ADMIN";
    /** Name shown to a requester for a staff message whose author left no name. */
    public static final String SUPPORT_SENDER_NAME = "Support";

    /* NMS notification of a staff reply. */
    /** Origin service name sent to NMS. */
    public static final String NMS_SOURCE_SERVICE = "rider-admin";
    /** NMS event (and template) of a staff reply. */
    public static final String REPLY_EVENT = "SUPPORT_TICKET_REPLY";
    /** Entity type the notification is about. */
    public static final String ENTITY_TYPE = SupportConstants.SUBJECT_TYPE;
    /** Template variable: ticket id. */
    public static final String VAR_TICKET_ID = "ticketId";
    /** Template variable: ticket reference. */
    public static final String VAR_TICKET_REFERENCE = "ticketReference";
    /** Template variable: ticket subject. */
    public static final String VAR_SUBJECT = "subject";
}
