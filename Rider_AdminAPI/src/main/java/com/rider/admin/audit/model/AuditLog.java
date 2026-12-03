package com.rider.admin.audit.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

@Data
@Document(collection = "audit_logs")
@DocumentTable("audit_logs")
public class AuditLog {

    @Id
    private String id;

    // Actor identity
    private String adminUserId;
    private String adminUserName;
    private String adminUserEmail;
    private String adminRole;

    // Action context
    private String action;
    private String httpMethod;
    private String endpoint;
    private String resourceType;
    private String resourceId;

    // Payload snapshots
    private Map<String, Object> requestPayload;
    private Map<String, Object> responsePayload;
    private Map<String, Object> before;
    private Map<String, Object> after;

    // Outcome
    private boolean success;
    private String errorCode;

    // Network
    private String ipAddress;
    private String userAgent;
    private String requestId;

    private Instant timestamp = Instant.now();
}
