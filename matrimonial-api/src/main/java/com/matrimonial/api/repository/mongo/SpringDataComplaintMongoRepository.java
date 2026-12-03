package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ComplaintDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import com.matrimonial.api.domain.ComplaintStatus;

import java.util.List;

interface SpringDataComplaintMongoRepository extends MongoRepository<ComplaintDocument, String> {
    List<ComplaintDocument> findByCustomerUserId(String customerUserId, org.springframework.data.domain.Pageable pageable);

    List<ComplaintDocument> findByTenantIdAndStatusNot(String tenantId, ComplaintStatus status, org.springframework.data.domain.Pageable pageable);

    List<ComplaintDocument> findByTenantIdAndFranchiseIdInAndStatusNot(String tenantId, java.util.Collection<String> franchiseIds, ComplaintStatus status, org.springframework.data.domain.Pageable pageable);

    List<ComplaintDocument> findByStatusAndFranchiseDueAtBefore(ComplaintStatus status, java.time.Instant now, org.springframework.data.domain.Pageable pageable);

}
