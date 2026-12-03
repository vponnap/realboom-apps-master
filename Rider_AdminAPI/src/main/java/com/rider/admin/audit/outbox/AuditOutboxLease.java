package com.rider.admin.audit.outbox;

import com.rider.admin.shared.persistence.DocumentTable;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** Single-row lease so only one service instance drains the outbox at a time. */
@Data
@Document(collection = AuditOutboxConstants.LEASE_COLLECTION)
@DocumentTable(AuditOutboxConstants.LEASE_COLLECTION)
public class AuditOutboxLease {

    @Id
    private String id;
    private String owner;
    private Instant leaseUntil;
}
