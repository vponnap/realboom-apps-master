package com.matrimonial.api.repository.document;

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
@Document(collection = "agent_ratings")
public class AgentRatingDocument {
    @Id
    private String id;
    private String tenantId;
    private String customerUserId;
    private String agentUserId;
    private String proposalId;
    private int score;
    private String comment;
    private Instant createdAt;
}
