package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.ComplaintCategory;
import com.matrimonial.api.domain.ComplaintStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "complaints")
public class ComplaintDocument {
    @Id
    private String id;
    private String tenantId;
    private String customerUserId;
    private String agentUserId;
    private String franchiseId;
    private ComplaintCategory category;
    private String message;
    private ComplaintStatus status;
    private Instant franchiseDueAt;
    private String resolution;
    private String resolvedByUserId;
    private Instant escalatedAt;
    private Instant resolvedAt;
    private Instant createdAt;
}
