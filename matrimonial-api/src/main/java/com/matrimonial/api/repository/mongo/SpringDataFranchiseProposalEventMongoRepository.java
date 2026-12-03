package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.FranchiseProposalEventDocument;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataFranchiseProposalEventMongoRepository extends MongoRepository<FranchiseProposalEventDocument, String> {
    List<FranchiseProposalEventDocument> findByProposalIdOrderByAtAsc(String proposalId);
}
