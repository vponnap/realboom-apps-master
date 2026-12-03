package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.AgentRatingDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataAgentRatingMongoRepository extends MongoRepository<AgentRatingDocument, String> {
    java.util.Optional<AgentRatingDocument> findByCustomerUserIdAndAgentUserIdAndProposalId(String customerUserId, String agentUserId, String proposalId);

    java.util.Optional<AgentRatingDocument> findByCustomerUserIdAndAgentUserIdAndProposalIdIsNull(String customerUserId, String agentUserId);

    List<AgentRatingDocument> findByAgentUserId(String agentUserId, org.springframework.data.domain.Pageable pageable);

}
