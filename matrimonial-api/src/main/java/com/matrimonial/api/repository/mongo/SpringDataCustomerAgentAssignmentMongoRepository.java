package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.CustomerAgentAssignmentDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataCustomerAgentAssignmentMongoRepository extends MongoRepository<CustomerAgentAssignmentDocument, String> {
    Optional<CustomerAgentAssignmentDocument> findByCustomerUserId(String customerUserId);

    List<CustomerAgentAssignmentDocument> findByTenantIdAndAgentUserId(String tenantId, String agentUserId);
}
