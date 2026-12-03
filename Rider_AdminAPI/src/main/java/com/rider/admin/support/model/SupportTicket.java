package com.rider.admin.support.model;

import com.rider.admin.shared.enums.SupportTicketStatus;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * A support ticket. Staff open them from the admin screen; customers and drivers open them from the apps through
 * {@code /api/v1/helpdesk/tickets} ({@link #requesterId}, {@link #requesterType} and {@link #tenantId} come from their
 * token). Postgres mode keeps the same fields in jsonb with matching indexes (Flyway V4).
 */
@Data
@Document(collection = "support_tickets")
@CompoundIndexes({
        @CompoundIndex(name = "requester_tickets", def = "{'tenantId': 1, 'requesterId': 1, 'createdAt': -1}"),
        @CompoundIndex(name = "tenant_status", def = "{'tenantId': 1, 'status': 1, 'createdAt': -1}")
})
@DocumentTable("support_tickets")
public class SupportTicket implements com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    private String ticketReference;

    /** Organization of the ticket (the requester's session organization); null on tickets stored before organizations. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    /** User id of the customer or driver who opened the ticket from an app; null for tickets staff opened. */
    private String requesterId;
    private RequesterType requesterType;

    private String subject;
    private TicketCategory category;

    /** Id of the source row when the ticket was copied from Rider_CustomerService (ops script); null otherwise. */
    @Indexed(unique = true, sparse = true)
    private String legacyId;
    private String raisedById;
    private String raisedByType; // USER, DRIVER, VENDOR
    private String relatedRideId;

    private String issueType;
    private String priority; // HIGH, MEDIUM, LOW
    private SupportTicketStatus status = SupportTicketStatus.OPEN;

    private String assignedTo;
    private Instant slaDeadline;
    private boolean slaBreach = false;

    private List<TicketMessage> messages;

    /** Time of the latest message visible to the requester (internal staff notes do not move it). */
    private Instant lastMessageAt;
    /** Support wrote something the requester has not read yet. */
    private boolean unreadForRequester;
    /** The requester wrote something support has not answered yet. */
    private boolean unreadForStaff;

    private String resolutionNotes;
    private String resolvedBy;
    private Instant resolvedAt;

    /**
     * Rider_WorkflowService process instance id for this ticket's resolution-confirmation
     * review (generic-review process, subjectType=SUPPORT_TICKET). Mirrors
     * OnboardingSubmissionEntity.workflowInstanceId. Null until requestResolutionReview() starts
     * a review.
     */
    private String workflowInstanceId;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
