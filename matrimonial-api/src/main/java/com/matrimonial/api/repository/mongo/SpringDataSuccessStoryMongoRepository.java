package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.SuccessStoryDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataSuccessStoryMongoRepository extends MongoRepository<SuccessStoryDocument, String> {
    List<SuccessStoryDocument> findByStatus(DomainEnums.ReviewStatus status);
    Page<SuccessStoryDocument> findByStatus(DomainEnums.ReviewStatus status, Pageable pageable);
    List<SuccessStoryDocument> findBySubmitterProfileId(String submitterProfileId);
    java.util.Optional<SuccessStoryDocument> findByProposalId(String proposalId);
}
